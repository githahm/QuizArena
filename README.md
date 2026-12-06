# QuizArena — quiz multijoueur réparti en Java

Mini-projet du module **Développement d'applications réparties** (LSI 3, FSS 2026-2027).

**Réalisé par :** Ahmed Jarboui et Chamseddine Younes

QuizArena est un jeu de quiz multijoueur en temps réel. Un joueur crée une salle, choisit un
pack de questions, partage le code de la salle, et tous les joueurs répondent en même temps
aux mêmes questions, avec un chrono. Le classement est mis à jour en direct et la salle a son
propre chat. Une partie des packs porte sur les cours de LSI (Java, réseaux, applications
réparties, bases de données, systèmes) : le jeu sert aussi d'outil de révision (*serious game*).

## Fonctionnalités

- 10 packs thématiques de 20 questions (Java, Réseaux, Applications réparties, Bases de données,
  Systèmes d'exploitation, Géographie, Histoire, Sciences, Sport, Tunisie)
- Salles privées avec code (ex. `K7QX`), réglage du nombre de questions et du temps par question
- Questions et ordre des réponses mélangés à chaque partie
- Score basé sur la rapidité (500 pts + jusqu'à 500 pts de bonus) et bonus de série (x1.5 dès 3 bonnes réponses d'affilée)
- Bonus à usage unique : **50/50** (retire deux mauvaises réponses) et **x2** (double les points)
- Explication affichée après chaque question
- Classement en direct, chat de salle, annonces d'événements (« X enchaîne 5 bonnes réponses ! »)
- Écran de résultats : podium, précision, meilleure série, temps de réponse moyen
- Hall of Fame global des meilleurs scores
- Interface graphique JavaFX (thème sombre)

## Technologies réparties utilisées

| Technologie | Rôle dans QuizArena | Pourquoi ce choix |
|---|---|---|
| **RMI** | Connexion, catalogue des packs, création / entrée / lancement des salles, Hall of Fame (`QuizService`) | Opérations de type requête/réponse : un appel de méthode distante est le modèle le plus naturel, avec exceptions métier typées (`QuizException`) |
| **Sockets TCP** | Déroulement temps réel de la partie : envoi des questions, réception des réponses horodatées, révélation, fin de partie (échange d'objets sérialisés) | Connexion persistante, faible latence, le serveur garde la maîtrise du temps. La bonne réponse n'est jamais envoyée avant la fin du chrono (anti-triche) |
| **JMS** (ActiveMQ, Topics) | Chat de salle, événements (arrivées, séries, vainqueur), classement en direct | Diffusion asynchrone 1→N découplée de la logique de jeu ; **sélecteurs JMS** (`room = 'K7QX'`) pour ne recevoir que sa salle |
| **JNDI** | Lookup de la `ConnectionFactory` et des topics JMS (`jndi.properties`), enregistrement et lookup du service RMI (`rmi://hôte:1099/QuizService`) | La configuration (URL du broker, noms physiques des topics) est externe au code |

### Architecture

```mermaid
flowchart LR
    subgraph Client["Client JavaFX (xN)"]
        UI[Écrans JavaFX]
        SC[ServerConnection]
        GC[GameConnection]
        JC[JmsClient]
    end
    subgraph Server["Serveur QuizArena"]
        RMI[QuizServiceImpl<br/>RMI]
        TCP[TcpGameServer<br/>1 thread / client]
        ROOM[GameRoom<br/>boucle de jeu]
        PUB[JmsPublisher]
        BRK[(Broker ActiveMQ<br/>embarqué ou Docker)]
    end
    SC -- "RMI :1099 (lookup JNDI)" --> RMI
    GC <-- "TCP :5000 objets sérialisés" --> TCP
    TCP --> ROOM
    RMI --> ROOM
    ROOM --> PUB
    PUB -- "events / leaderboard" --> BRK
    JC -- "chat (publish)" --> BRK
    BRK -- "chat / events / leaderboard<br/>(sélecteur room)" --> JC
```

Déroulement d'une partie :

1. **RMI** : `login` → `createRoom` / `joinRoom` (le serveur renvoie le code de la salle)
2. **TCP** : le client ouvre le canal de jeu et envoie `Hello(token, salle)`
3. **RMI** : l'hôte appelle `startGame`, le serveur lance la boucle de jeu dans un thread dédié
4. **TCP** : pour chaque question, `Question` → `Answer` → `Reveal` (points, série, explication)
5. **JMS** : après chaque question, le classement est publié sur le topic `quiz.leaderboard`
6. **TCP** : `GameOver` avec le classement final ; **JMS** : annonce du vainqueur

### Qualité technique

- **Concurrence** : un thread par client TCP (pool), une boucle de jeu par salle ; état de la salle protégé
  par moniteur (`synchronized`, `wait`/`notifyAll` pour attendre les réponses) ; envois réseau
  toujours faits hors verrou ; session JMS protégée (non thread-safe).
- **Sécurité** : filtre de désérialisation (`ObjectInputFilter`) sur le socket, n'autorisant que les classes
  du protocole ; jetons de session aléatoires (`SecureRandom`) ; validation côté serveur de
  toutes les actions (réponse hors délai, double réponse, bonus déjà utilisé…).
- **Robustesse** : une panne du broker JMS n'interrompt pas la partie ; déconnexion d'un joueur gérée
  (la partie continue sans l'attendre) ; nettoyage automatique des salles inactives.
- **Interface** : tous les appels réseau se font hors du thread JavaFX (`Async`), les callbacks y sont ramenés
  par `Platform.runLater`.

## Organisation du code

```
quiz-arena/
├── quiz-common/          # partagé client/serveur
│   └── com.quiz.common
│       ├── rmi/          # QuizService (interface Remote), QuizException
│       ├── protocol/     # GameMessage (protocole TCP), GameStreams (flux + filtre)
│       ├── jms/          # JmsNames (noms JNDI, sélecteurs), JndiConfig
│       └── model/        # PackInfo, RoomInfo, PlayerResult, HallOfFameEntry, PowerUp
├── quiz-server/
│   └── com.quiz.server
│       ├── ServerMain    # démarrage : broker, JMS, TCP, RMI
│       ├── rmi/          # QuizServiceImpl
│       ├── net/          # TcpGameServer, ClientHandler
│       ├── game/         # RoomManager, GameRoom, Scoring, HallOfFame
│       ├── jms/          # JmsPublisher
│       ├── broker/       # EmbeddedBroker (ActiveMQ)
│       ├── data/         # PackRepository (+ resources/packs/*.json)
│       └── session/      # SessionManager
├── quiz-client/
│   └── com.quiz.client
│       ├── QuizApp       # application JavaFX, navigation, aiguillage des messages
│       ├── net/          # ServerConnection (RMI), GameConnection (TCP), JmsClient (JMS)
│       └── ui/           # LoginView, LobbyView, RoomView, GameView, ResultsView, ChatPane
└── docker-compose.yml    # broker ActiveMQ externe (optionnel)
```

## Prise en main

### Prérequis

- JDK 21 ou plus récent
- Maven 3.8+ (ou celui intégré à IntelliJ IDEA)
- Docker (optionnel)

### Compilation

```bash
mvn clean package
```

Produit deux jars exécutables : `quiz-server/target/quiz-server.jar` et `quiz-client/target/quiz-client.jar`.

### Lancement

1. **Serveur** (démarre aussi un broker ActiveMQ embarqué) :
   ```bash
   java -jar quiz-server/target/quiz-server.jar
   ```
   ou `run-server.bat` sous Windows.
2. **Clients** : lancer un client par joueur :
   ```bash
   java -jar quiz-client/target/quiz-client.jar
   ```
   ou `run-client.bat`.
3. Dans chaque client : choisir un pseudo, garder `localhost` comme serveur, se connecter.
4. Un joueur choisit un pack et crée une salle ; les autres rejoignent avec le code (ou depuis la liste des salles ouvertes).
5. L'hôte lance la partie.

**Jouer en réseau local** : lancer le serveur avec l'adresse IP de la machine, puis saisir cette IP dans les clients.

```bash
java -jar quiz-server/target/quiz-server.jar --host=192.168.1.10
```

Ports à ouvrir : 1099-1100 (RMI), 5000 (jeu TCP), 61616 (JMS).

**Broker externe avec Docker** (optionnel) :

```bash
docker compose up -d          # ActiveMQ sur 61616, console web sur http://localhost:8161
java -jar quiz-server/target/quiz-server.jar   # détecte le broker et l'utilise
```

### Options du serveur

| Option | Défaut | Description |
|---|---|---|
| `--host=` | `localhost` | Adresse annoncée aux clients RMI |
| `--rmi-port=` | `1099` | Port du registre RMI (l'objet distant est exporté sur port + 1) |
| `--game-port=` | `5000` | Port du serveur de jeu TCP |
| `--broker-port=` | `61616` | Port du broker embarqué |
| `--broker=` | — | URL d'un broker externe (désactive le broker embarqué) |

## Ajouter un pack de questions

Créer un fichier JSON dans `quiz-server/src/main/resources/packs/` et l'ajouter à `index.json` :

```json
{
  "id": "monpack",
  "name": "Mon pack",
  "description": "Description courte",
  "icon": "★",
  "category": "Culture générale",
  "questions": [
    {
      "question": "Texte de la question ?",
      "choices": ["Réponse A", "Réponse B", "Réponse C", "Réponse D"],
      "answer": 1,
      "difficulty": 2,
      "explanation": "Affichée après la question."
    }
  ]
}
```

`answer` est l'indice (0 à 3) de la bonne réponse. Les packs sont validés au démarrage du serveur.

## Pistes d'évolution

- Monitoring des serveurs de jeu par sondes UDP
- Persistance du Hall of Fame (base de données)
- Chiffrement TLS du canal de jeu (`SSLSocket`)
- Mode révision en solo avec questions ratées à revoir
