package client;

import chess.*;
import com.google.gson.Gson;
import model.AuthData;
import model.GameData;
import model.UserData;
import ui.BoardDrawer;
import websocket.commands.MakeMoveCommand;
import websocket.commands.UserGameCommand;
import websocket.messages.ErrorMessage;
import websocket.messages.LoadGameMessage;
import websocket.messages.NotificationMessage;
import websocket.messages.ServerMessage;

import java.util.*;

public class ChessClient implements ServerMessageObserver{

    private ServerFacade serverFacade;
    private String authToken;
    private HashMap<Integer, Integer> games = new HashMap<>();
    private State state = State.LOGGED_OUT;
    private WebSocketFacade ws;
    private ChessGame.TeamColor teamColor;
    private ChessGame currentGame;
    private Integer currentID;

    private String preHelp() {
        return "register <USERNAME> <PASSWORD> <EMAIL> - create an account\n"
                + "login <USERNAME> <PASSWORD> - access account\n"
                + "quit - quit program\n"
                + "help - get help\n";
    }

    private String postHelp() {
        return "create <GAME_NAME> - create a game\n"
                + "logout - logout of server\n"
                + "list - list games\n"
                + "play <GAME_NUMBER> <TEAM_COLOR> - join a game\n"
                + "observe <GAME_NUMBER> - watch a game\n"
                + "help - get help\n";
    }

    private String gameHelp() {
        return "redraw - redraw the game\n"
                + "leave - leave game\n"
                + "move <START_POSITION> <END_POSITION> option: <PROMO_PIECE> - move\n"
                + "resign - forfeit game\n"
                + "highlight <POSITION> - highlight\n"
                + "help - get help\n";
    }

    public State getState() {
        return state;
    }

    private String register (String[] tokens) {
        try {
            if (tokens.length != 4) {
                return "Usage: register <USERNAME> <PASSWORD> <EMAIL>";
            }
            AuthData auth = serverFacade.register(new UserData(tokens[1], tokens[2], tokens[3]));
            authToken = auth.authToken();
            state = State.LOGGED_IN;
            return "Registration success. Welcome " + tokens[1];
        }
        catch (ResponseException rE) {
            return "Registration failed: The username may already be taken";
        }
    }

    private String login (String[] tokens) {
        try {
            if (tokens.length != 3) {
                return "Usage: login <USERNAME> <PASSWORD>";
            }
            AuthData auth = serverFacade.login(tokens[1], tokens[2]);
            authToken = auth.authToken();
            state = State.LOGGED_IN;
            return "Login success. Welcome " + tokens[1];
        }
        catch (ResponseException rE) {
            return "Login failed: Wrong username or password";
        }
    }

    private String logout () {
        try {
            serverFacade.logout(authToken);
            authToken = null;
            state = State.LOGGED_OUT;
            return "Logout success. Goodbye ";
        }
        catch (ResponseException rE) {
            return "Logout failed: Try again";
        }
    }

    private String create (String[] tokens) {
        try {
            if (tokens.length != 2) {
                return "Usage: create <GAME_NAME>";
            }
            serverFacade.createGame(authToken, tokens[1]);
            return "Game created successfully";
        }
        catch (ResponseException rE) {
            return "Create game failed: Try again";
        }
    }

    private String list () {
        try {
            games.clear();
            Collection<GameData> chessGames = serverFacade.listGames(authToken);
            int gameCounter = 1;
            String output = "";
            String whitePlayer;
            String blackPlayer;
            for (GameData chessGame : chessGames) {
                games.put(gameCounter, chessGame.gameID());
                whitePlayer = playerInterpreter(chessGame.whiteUsername());
                blackPlayer = playerInterpreter(chessGame.blackUsername());
                output = output + gameCounter + " "
                        + chessGame.gameName()
                        + ": White-player = " + whitePlayer
                        + ", Black-player = " + blackPlayer
                        + "\n";
                gameCounter += 1;
            }
            return output;
        }
        catch (ResponseException rE) {
            return "list games failed: Try again";
        }
    }

    private String play (String[] tokens) {
        try {
            if (tokens.length != 3) {
                return "Usage: play <GAME_NUMBER> <TEAM_COLOR>";
            }
            int gameNumber = Integer.parseInt(tokens[1]);
            if (!games.containsKey(gameNumber)) {
                return "Error: game not listed / game does not exist";
            }
            serverFacade.joinGame(authToken, tokens[2].toUpperCase(), games.get(gameNumber));
            ChessBoard board = new ChessBoard();
            board.resetBoard();
            //ChessGame.TeamColor teamColor;
            if (tokens[2].toUpperCase().equals("WHITE")) {
                teamColor = ChessGame.TeamColor.WHITE;
            }
            else {
                teamColor = ChessGame.TeamColor.BLACK;
            }
            //BoardDrawer.drawBoard(board, teamColor);
            state = State.IN_GAME;
            currentID = games.get(gameNumber);
            ws = new WebSocketFacade(this);
            UserGameCommand connectCommand = new UserGameCommand(UserGameCommand.CommandType.CONNECT,
                    authToken, currentID);
            String connectJson = new Gson().toJson(connectCommand);
            ws.send(connectJson);
            return "Game joined successfully";
        }
        catch (NumberFormatException nFE) {
            return "Play game failed: Enter your game number as a digit";
        }
        catch (Exception rE) {
            return "Play game failed: Try again";
        }
    }

    private String observe (String[] tokens) {
        try {
            if (tokens.length != 2) {
                return "Usage: play <GAME_NUMBER>";
            }
            int gameNumber = Integer.parseInt(tokens[1]);
            if (!games.containsKey(gameNumber)) {
                return "Error: game not listed / game does not exist";
            }
            //draw board
            teamColor = ChessGame.TeamColor.WHITE;
            currentID = games.get(gameNumber);
            state = State.IN_GAME;
            ws = new WebSocketFacade(this);
            UserGameCommand connectCommand = new UserGameCommand(UserGameCommand.CommandType.CONNECT,
                    authToken, currentID);
            String connectJson = new Gson().toJson(connectCommand);
            ws.send(connectJson);
            return "Observing game: " + gameNumber;
        }
        catch (NumberFormatException nFE) {
            return "Play game failed: Enter your game number as a digit";
        }
        catch (Exception e) {
            return "Error: " + e.getMessage();
        }
    }

    private String redraw (String[] tokens) {
            BoardDrawer.drawBoard(currentGame.getBoard(), teamColor);
            return "";
    }

    private String leave (String[] tokens) {
       try {
           UserGameCommand leaveCommand = new UserGameCommand(UserGameCommand.CommandType.LEAVE,
                   authToken, currentID);
           String connectJson = new Gson().toJson(leaveCommand);
           ws.send(connectJson);
           state = State.LOGGED_IN;
           return "you left the game";
       }
       catch (Exception e) {
           return "Error: " + e.getMessage();
        }
    }

    private String move (String[] tokens) {
        try{
            if (tokens.length < 3 || tokens.length > 4) {
                return "Usage: move <START_POSITION> <END_POSITION> OPTION:<PROMOTION_PIECE>";
            }
            ChessPiece.PieceType promoPiece = null;
            if (tokens.length == 4){
                promoPiece = ChessPiece.PieceType.valueOf(tokens[3].toUpperCase());
            }
            ChessPosition startPosition = parsePosition(tokens[1]);
            ChessPosition endPosition = parsePosition(tokens[2]);
            ChessMove chessMove = new ChessMove(startPosition, endPosition, promoPiece);
            MakeMoveCommand moveCommand = new MakeMoveCommand(chessMove, authToken, currentID);
            String moveJson = new Gson().toJson(moveCommand);
            ws.send(moveJson);
            return "";
        }
        catch (Exception e) {
            return "Error: " + e.getMessage();
        }
    }

    private String resign(String[] tokens) {
        try {
            System.out.print("Are you sure you want to resign? (answer yes/no)");
            String response = new Scanner(System.in).nextLine();
            if ((!response.equalsIgnoreCase("yes") && (!response.equalsIgnoreCase("no")))) {
                return "Answer: yes/no";
            }
            if (!response.equalsIgnoreCase("yes")) {
                return "Resignation cancelled";
            }
            UserGameCommand resignCommand = new UserGameCommand(UserGameCommand.CommandType.RESIGN,
                    authToken, currentID);
            String resignJson = new Gson().toJson(resignCommand);
            ws.send(resignJson);
            return "";
        }
        catch (Exception e) {
            return "Error: " + e.getMessage();
        }
    }

    private String highlightMoves(String[] tokens) {
        try {
            ChessPosition piecePosition = parsePosition(tokens[1]);
            Collection<ChessMove> validMoves = currentGame.validMoves(piecePosition);
            Set<ChessPosition> endSqrs = new HashSet<>();
            for (ChessMove validMove : validMoves) {
                endSqrs.add(validMove.getEndPosition());
            }
            BoardDrawer.drawBoard(currentGame.getBoard(), teamColor, endSqrs);
            return "";
        }
        catch (Exception e) {
            return "Error: " + e.getMessage();
        }
    }

    private String playerInterpreter (String teamUsername) {
        if (teamUsername == null) {
            return "(empty)";
        }
        else {
            return teamUsername;
        }
    }

    public ChessClient(int port) {
        this.serverFacade = new ServerFacade(port);
    }

    public String preloginEval (String[] tokens) {
        return switch (tokens[0]) {
            case "register" -> register(tokens);
            case "login" -> login(tokens);
            case "help" -> preHelp();
            case "quit" -> "Goodbye";
            default -> "Unknown command. Type help.";
        };
    }

    public String postloginEval (String[] tokens) {
        return switch (tokens[0]) {
            case "logout" -> logout();
            case "create" -> create(tokens);
            case "list" -> list();
            case "play" -> play(tokens);
            case "observe" -> observe(tokens);
            case "help" -> postHelp();
            case "quit" -> "Goodbye";
            default -> "Unknown command. Type help.";
        };
    }

    public String gameplayEval (String[] tokens) {
        return switch (tokens[0]) {
            case "help" -> gameHelp();
            case "redraw" -> redraw(tokens);
            case "leave" -> leave(tokens);
            case "move" -> move(tokens);
            case "resign" -> resign(tokens);
            case "highlight" -> highlightMoves(tokens);
            case "quit" -> "Goodbye";
            default -> "Unknown command. Type help.";
        };
    }

    public String eval (String input) {
        String[] tokens = input.split(" ");
        return switch (state) {
            case LOGGED_OUT -> preloginEval(tokens);
            case LOGGED_IN -> postloginEval(tokens);
            case IN_GAME -> gameplayEval(tokens);
        };
    }

    public boolean isLoggedIn () {
        if (authToken != null) {
            return true;
        }
        else {
            return false;
        }
    }

    private ChessPosition parsePosition(String text) {
        //extract letter and digit
        char letter = text.charAt(0);
        char digit = text.charAt(1);
        //traslate to row and col
        int col = letter - 'a' + 1;
        int row = digit - '0';
        //translate to position
        return new ChessPosition(row, col);

    }

    @Override
    public void notify(ServerMessage message) {
        System.out.println();
        if (message instanceof LoadGameMessage loadGame) {
            currentGame = loadGame.getGame();
            BoardDrawer.drawBoard(currentGame.getBoard(), teamColor);
        }
        else if (message instanceof NotificationMessage notification) {
            System.out.println(notification.getMessage());
        }
        else if (message instanceof ErrorMessage error) {
            System.out.println(error.getErrorMessage());
        }
        System.out.print("[IN_GAME]>>>");
    }
}
