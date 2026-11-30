package server;

import com.google.gson.Gson;
import dataaccess.AuthDAO;
import dataaccess.DataAccessException;
import dataaccess.GameDAO;
import io.javalin.websocket.*;
import model.AuthData;
import org.jetbrains.annotations.NotNull;
import websocket.commands.UserGameCommand;
import websocket.messages.ErrorMessage;

public class WebSocketHandler implements WsConnectHandler, WsMessageHandler, WsCloseHandler {

    private final AuthDAO authDAO;
    private final GameDAO gameDAO;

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

    private void connect(UserGameCommand command, WsMessageContext wsMessageContext) throws DataAccessException {
        //get the authToken from the command
        String authToken = command.getAuthToken();
        AuthData authData = authDAO.getAuthToken(authToken);
        if (authData == null) {
            //error message
            ErrorMessage error = new ErrorMessage("Error: unauthorized");
            //package message
            String json = new Gson().toJson(error);
            //send message
            wsMessageContext.send(json);
            //stop
            return;
        }
    }
}
