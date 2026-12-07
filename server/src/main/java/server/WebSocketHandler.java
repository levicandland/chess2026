package server;

import chess.ChessGame;
import chess.ChessPosition;
import chess.InvalidMoveException;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dataaccess.AuthDAO;
import dataaccess.DataAccessException;
import dataaccess.GameDAO;
import io.javalin.websocket.*;
import model.AuthData;
import model.GameData;
import org.jetbrains.annotations.NotNull;
import service.BadRequestException;
import service.UnauthorizedException;
import websocket.commands.MakeMoveCommand;
import websocket.commands.UserGameCommand;
import websocket.messages.ErrorMessage;
import websocket.messages.LoadGameMessage;
import websocket.messages.NotificationMessage;

import java.io.IOException;

import static chess.ChessGame.TeamColor.BLACK;
import static chess.ChessGame.TeamColor.WHITE;

public class WebSocketHandler implements WsConnectHandler, WsMessageHandler, WsCloseHandler {

    private final AuthDAO authDAO;
    private final GameDAO gameDAO;
    private final ConnectionManager connections = new ConnectionManager();
    private final Gson gson = new GsonBuilder().enableComplexMapKeySerialization().create();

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
        UserGameCommand command = gson.fromJson(json, UserGameCommand.class);
        //if command is make move catch the move
        MakeMoveCommand makeMoveCommand;
        try {
            switch(command.getCommandType()) {
                case CONNECT -> connect(command, wsMessageContext);
                case MAKE_MOVE -> makeMove(makeMoveCommand = gson.fromJson(json,
                        MakeMoveCommand.class), wsMessageContext);
                case LEAVE -> leave(command, wsMessageContext);
                case RESIGN -> resign(command, wsMessageContext);
            }
        } catch (Exception e) {
            //error message
            ErrorMessage error = new ErrorMessage("Error: " + e.getMessage());
            //package message
            String errorJson = gson.toJson(error);
            //send message
            wsMessageContext.send(errorJson);
        }
    }

    private AuthData getAuthData (String authToken) throws UnauthorizedException, DataAccessException {
        AuthData authData = authDAO.getAuthToken(authToken);
        if (authData == null) {
            throw new UnauthorizedException("unauthorized");
        }
        return authData;
    }

    private GameData getGameData (int gameID) throws BadRequestException, DataAccessException {
        GameData gameData = gameDAO.getGameData(gameID);
        if (gameData == null) {
            throw new BadRequestException("game not found");
        }
        return gameData;
    }

    private void resign(UserGameCommand command, WsMessageContext wsMessageContext)
            throws UnauthorizedException, DataAccessException, BadRequestException, IOException {
        //get auth
        AuthData authData = getAuthData(command.getAuthToken());
        //get game
        GameData gameData = getGameData(command.getGameID());
        //Get username
        String username = authData.username();
        //if observer
        if (!username.equals(gameData.whiteUsername())
                && !username.equals(gameData.blackUsername())) {
            throw new BadRequestException("cannot resign as observer");
        }
        //is game already over?
        if (gameData.game().isGameOver()) {
            throw new BadRequestException("game is over");
        }
        //end game
        gameData.game().setGameOver(true);
        //update gameData
        gameDAO.updateGame(gameData);
        //notify
        NotificationMessage notification = new NotificationMessage(username + " resigned");
        //broadcast
        connections.broadcast(gameData.gameID(), null, notification);
    }

    private void leave(UserGameCommand command, WsMessageContext wsMessageContext) throws
            UnauthorizedException, DataAccessException, BadRequestException, IOException {
        //get auth
        AuthData authData = getAuthData(command.getAuthToken());
        //get game
        GameData gameData = getGameData(command.getGameID());
        //Get username
        String username = authData.username();
        //update game
        if (username.equals(gameData.whiteUsername())) {
            GameData updatedGame = new GameData(gameData.gameID(), null,
                    gameData.blackUsername(), gameData.gameName(), gameData.game());
            gameDAO.updateGame(updatedGame);
        }
        else if (username.equals(gameData.blackUsername())) {
            GameData updatedGame = new GameData(gameData.gameID(), gameData.whiteUsername(),
                    null, gameData.gameName(), gameData.game());
            gameDAO.updateGame(updatedGame);
        }
        //remove from chart
        connections.remove(gameData.gameID(), wsMessageContext.session);
        //notification
        NotificationMessage notification = new NotificationMessage(username + " left the game");
        //broadcast
        connections.broadcast(gameData.gameID(), wsMessageContext.session, notification);
    }

    private void makeMove(MakeMoveCommand makeMoveCommand, WsMessageContext wsMessageContext) throws
            BadRequestException, DataAccessException, UnauthorizedException, InvalidMoveException, IOException {
        //get auth
        AuthData authData = getAuthData(makeMoveCommand.getAuthToken());
        //get game
        GameData gameData = getGameData(makeMoveCommand.getGameID());
        //valid timing?
        if (gameData.game().isGameOver()) {
            throw new BadRequestException("game is over");
        }
        //who's who
        //Get username
        String username = authData.username();
        //Determine role of said player
        ChessGame.TeamColor thisColor;
        if (username.equals(gameData.whiteUsername())) {
            thisColor = WHITE;
            if (!thisColor.equals(gameData.game().getTeamTurn())) {
                throw new BadRequestException("It's not your turn");
            }
        }
        else if (username.equals(gameData.blackUsername())) {
            thisColor = BLACK;
            if (!thisColor.equals(gameData.game().getTeamTurn())) {
                throw new BadRequestException("It's not your turn");
            }
        }
        else {
            throw new BadRequestException("You cannot move, you are an observer");
        }
        //call make move
        gameData.game().makeMove(makeMoveCommand.getMove());
        //update gameData
        gameDAO.updateGame(gameData);
        //build notificationMessage
        ChessGame.TeamColor paren;
        if (gameData.game().getTeamTurn() == ChessGame.TeamColor.WHITE) {
            paren = ChessGame.TeamColor.BLACK;
        }
        else {
            paren = ChessGame.TeamColor.WHITE;
        }
        NotificationMessage notification = new NotificationMessage(username +
                "(" + paren + ")" + " moved from "
                + positionParser(makeMoveCommand.getMove().getStartPosition()) + " to "
                + positionParser(makeMoveCommand.getMove().getEndPosition()));
        //broadcast notification to others and requestor
        connections.broadcast(gameData.gameID(), wsMessageContext.session, notification);
        //get loadGame
        LoadGameMessage loadGame = new LoadGameMessage(gameData.game());
        String loadGameJson = gson.toJson(loadGame);
        //send loadGame
        connections.broadcast(gameData.gameID(), wsMessageContext.session, loadGame);
        wsMessageContext.send(loadGameJson);

        //identify opponent
        ChessGame.TeamColor opponentColor;
        if (username.equals(gameData.whiteUsername())) {
            opponentColor = BLACK;
        }
        else {
            opponentColor = WHITE;
        }
        //if opponentColor is in checkmate -> notify everyone! + mark game over
        if (gameData.game().isInCheckmate(opponentColor)) {
            //end game
            gameData.game().setGameOver(true);
            //update gameData
            gameDAO.updateGame(gameData);
            //build notificationMessage
            ChessGame.TeamColor paren;
            if (gameData.game().getTeamTurn() == ChessGame.TeamColor.WHITE) {
                paren = ChessGame.TeamColor.BLACK;
            }
            else {
                paren = ChessGame.TeamColor.WHITE;
            }
            NotificationMessage gameNotification = new NotificationMessage(username +
                    "(" + paren + ")" + " is in checkMate. That's game.");
            //broadcast notification to others and requestor
            connections.broadcast(gameData.gameID(), wsMessageContext.session, notification);
            String gameNotificationJson = gson.toJson(gameNotification);
            wsMessageContext.send(gameNotificationJson);
        }
        //else if opponentColor is instalemate -> notify everyone! + mark game over
        else if (gameData.game().isInStalemate(opponentColor)) {
            //end game
            gameData.game().setGameOver(true);
            //update gameData
            gameDAO.updateGame(gameData);
            //build notificationMessage
            NotificationMessage gameNotification = new NotificationMessage("Stalemate. That's game.");
            //broadcast notification to others and requestor
            connections.broadcast(gameData.gameID(), wsMessageContext.session, notification);
            String gameNotificationJson = gson.toJson(gameNotification);
            wsMessageContext.send(gameNotificationJson);
        }
        //else if opponentColor is in Check -> notify everyone! + game continues
        else if (gameData.game().isInCheck(opponentColor)) {
            //build notificationMessage
            ChessGame.TeamColor paren;
            if (gameData.game().getTeamTurn() == ChessGame.TeamColor.WHITE) {
                paren = ChessGame.TeamColor.BLACK;
            }
            else {
                paren = ChessGame.TeamColor.WHITE;
            }
            NotificationMessage gameNotification = new NotificationMessage(username +
                    "(" + paren + ")" + " is in check.");
            //broadcast notification to others and requestor
            connections.broadcast(gameData.gameID(), wsMessageContext.session, notification);
            String gameNotificationJson = gson.toJson(gameNotification);
            wsMessageContext.send(gameNotificationJson);
        }
    }

    private void connect(UserGameCommand command, WsMessageContext wsMessageContext) throws
            DataAccessException, IOException, UnauthorizedException, BadRequestException {
        //get auth
        AuthData authData = getAuthData(command.getAuthToken());
        //get game
        GameData gameData = getGameData(command.getGameID());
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
        //get loadGame
        LoadGameMessage loadGame = new LoadGameMessage(gameData.game());
        String loadGameJson = gson.toJson(loadGame);
        //send loadGame
        wsMessageContext.send(loadGameJson);
    }

    private String positionParser(ChessPosition position) {
        int col = position.getColumn();
        char letter = (char) ('a' + col - 1);
        return "" + letter + position.getRow();
    }
}
