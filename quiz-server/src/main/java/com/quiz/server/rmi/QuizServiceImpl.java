package com.quiz.server.rmi;

import com.quiz.common.model.HallOfFameEntry;
import com.quiz.common.model.PackInfo;
import com.quiz.common.model.RoomInfo;
import com.quiz.common.rmi.QuizException;
import com.quiz.common.rmi.QuizService;
import com.quiz.server.data.PackRepository;
import com.quiz.server.game.GameRoom;
import com.quiz.server.game.HallOfFame;
import com.quiz.server.game.RoomManager;
import com.quiz.server.session.SessionManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.Serial;
import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;
import java.util.List;

/**
 * Implémentation de l'objet distant RMI. Les appels RMI arrivent sur des
 * threads différents : toutes les structures sous-jacentes sont thread-safe.
 */
public final class QuizServiceImpl extends UnicastRemoteObject implements QuizService {

    @Serial
    private static final long serialVersionUID = 1L;
    private static final Logger LOG = LoggerFactory.getLogger(QuizServiceImpl.class);

    private final transient SessionManager sessions;
    private final transient RoomManager rooms;
    private final transient PackRepository packs;
    private final transient HallOfFame hallOfFame;
    private final int gamePort;

    public QuizServiceImpl(int exportPort, SessionManager sessions, RoomManager rooms, PackRepository packs,
                           HallOfFame hallOfFame, int gamePort) throws RemoteException {
        super(exportPort);
        this.sessions = sessions;
        this.rooms = rooms;
        this.packs = packs;
        this.hallOfFame = hallOfFame;
        this.gamePort = gamePort;
    }

    @Override
    public String login(String nickname) throws QuizException {
        String token = sessions.open(nickname);
        LOG.info("Connexion RMI : {}", nickname.strip());
        return token;
    }

    @Override
    public void logout(String token) {
        sessions.close(token).ifPresent(name -> {
            rooms.removeEverywhere(name);
            LOG.info("Déconnexion : {}", name);
        });
    }

    @Override
    public List<PackInfo> listPacks() {
        return packs.list();
    }

    @Override
    public RoomInfo createRoom(String token, String packId, int questionCount, int secondsPerQuestion)
            throws QuizException {
        String name = sessions.require(token);
        GameRoom room = rooms.create(name, packId, questionCount, secondsPerQuestion);
        room.addPlayer(name);
        return room.snapshot();
    }

    @Override
    public RoomInfo joinRoom(String token, String roomCode) throws QuizException {
        String name = sessions.require(token);
        GameRoom room = rooms.get(roomCode);
        room.addPlayer(name);
        return room.snapshot();
    }

    @Override
    public void leaveRoom(String token, String roomCode) {
        try {
            String name = sessions.require(token);
            rooms.get(roomCode).removePlayer(name);
        } catch (QuizException e) {
            LOG.debug("leaveRoom ignoré : {}", e.getMessage());
        }
    }

    @Override
    public void startGame(String token, String roomCode) throws QuizException {
        String name = sessions.require(token);
        rooms.start(rooms.get(roomCode), name);
    }

    @Override
    public List<RoomInfo> listOpenRooms() {
        return rooms.openRooms();
    }

    @Override
    public List<HallOfFameEntry> getHallOfFame() {
        return hallOfFame.top();
    }

    @Override
    public int getGamePort() {
        return gamePort;
    }
}
