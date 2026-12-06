package com.quiz.common.rmi;

import com.quiz.common.model.HallOfFameEntry;
import com.quiz.common.model.PackInfo;
import com.quiz.common.model.RoomInfo;

import java.rmi.Remote;
import java.rmi.RemoteException;
import java.util.List;

/**
 * Interface distante (RMI) : opérations de type requête/réponse
 * (connexion, catalogue, gestion des salles, classement global).
 * <p>
 * Le déroulement temps réel d'une partie passe, lui, par les sockets TCP,
 * et les événements diffusés (chat, classement live) par JMS.
 */
public interface QuizService extends Remote {

    /** Nom sous lequel le service est enregistré dans le registre RMI. */
    String SERVICE_NAME = "QuizService";

    /** Ouvre une session et renvoie un jeton à présenter pour les appels suivants. */
    String login(String nickname) throws RemoteException, QuizException;

    void logout(String token) throws RemoteException;

    List<PackInfo> listPacks() throws RemoteException;

    RoomInfo createRoom(String token, String packId, int questionCount, int secondsPerQuestion)
            throws RemoteException, QuizException;

    RoomInfo joinRoom(String token, String roomCode) throws RemoteException, QuizException;

    void leaveRoom(String token, String roomCode) throws RemoteException;

    /** Lance la partie (réservé à l'hôte de la salle). */
    void startGame(String token, String roomCode) throws RemoteException, QuizException;

    /** Salles en attente de joueurs. */
    List<RoomInfo> listOpenRooms() throws RemoteException;

    List<HallOfFameEntry> getHallOfFame() throws RemoteException;

    /** Port TCP du serveur de jeu temps réel. */
    int getGamePort() throws RemoteException;
}
