package server;

import com.google.gson.Gson;
import dataaccess.AuthDAO;
import dataaccess.DataAccessException;
import dataaccess.GameDAO;
import io.javalin.websocket.*;
import model.AuthData;
import model.GameData;
import org.jetbrains.annotations.NotNull;
import websocket.commands.UserGameCommand;
import websocket.messages.ErrorMessage;
import websocket.messages.LoadGameMessage;
import websocket.messages.NotificationMessage;

import java.io.IOException;

public class WebSocketHandler implements WsConnectHandler, WsMessageHandler, WsCloseHandler {

    private final AuthDAO authDAO;
    private final GameDAO gameDAO;
    private final ConnectionManager connections = new ConnectionManager();

    public WebSocketHandler (AuthDAO authDAO, GameDAO gameDAO) {
        //make this parameter mine
        this.gameDAO = gameDAO;
        this.authDAO = authDAO;
    }

    @Override
    public void handleClose(@NotNull WsCloseContext wsCloseContext) throws Exception {

    }

    @Override
    public void handleConnect(@NotNull WsConnectContext wsConnectContext) throws Exception {

    }

    @Override
    public void handleMessage(@NotNull WsMessageContext wsMessageContext) throws Exception {
        //get text
        String json = wsMessageContext.message();
        //turn text into java object
        UserGameCommand command = new Gson().fromJson(json, UserGameCommand.class);
        switch(command.getCommandType()) {
            case CONNECT -> connect(command, wsMessageContext);
            case MAKE_MOVE -> makeMove();
            case LEAVE -> leave();
            case RESIGN -> resign();
        }
    }

    private void resign() {

    }

    private void leave() {

    }

    private void makeMove() {

    }

    private void connect(UserGameCommand command, WsMessageContext wsMessageContext) throws DataAccessException, IOException {
        //get the authToken from the command
        String authToken = command.getAuthToken();
        AuthData authData = authDAO.getAuthToken(authToken);
        if (authData == null) {
            //error message
            ErrorMessage authError = new ErrorMessage("Error: unauthorized");
            //package message
            String authJson = new Gson().toJson(authError);
            //send message
            wsMessageContext.send(authJson);
            //stop
            return;
        }
        //get game
        GameData gameData = gameDAO.getGameData(command.getGameID());
        if (gameData == null) {
            //error message
            ErrorMessage gameError = new ErrorMessage("Error: game not found");
            //package message
            String gameJson = new Gson().toJson(gameError);
            //send message
            wsMessageContext.send(gameJson);
            //stop
            return;
        }
        //seat player at game table
        connections.add(command.getGameID(), wsMessageContext.session);
        //Get username
        String username = authData.username();
        //Determine role of said player
        String role;
        if (username.equals(gameData.whiteUsername())) {
            role = "white";
        }
        else if (username.equals(gameData.blackUsername())) {
            role = "black";
        }
        else {
            role = "observer";
        }
        //build notificationMessage
        NotificationMessage notification = new NotificationMessage(username + " joined as " + role);
        //broadcast
        connections.broadcast(gameData.gameID(), wsMessageContext.session, notification);
        //get message
        LoadGameMessage loadGame = new LoadGameMessage(gameData.game());
        String loadGameJson = new Gson().toJson(loadGame);
        //send message
        wsMessageContext.send(loadGameJson);
    }
}
