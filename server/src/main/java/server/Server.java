package server;

import dataaccess.AuthDAO;
import dataaccess.DataAccessException;
import dataaccess.GameDAO;
import dataaccess.UserDAO;
import dataaccess.sql.MySQLAuthDAO;
import dataaccess.sql.MySQLGameDAO;
import dataaccess.sql.MySQLUserDAO;
import io.javalin.Javalin;
import service.ClearService;
import service.GameService;
import service.UserService;

import java.time.Duration;

public class Server {

    private final Javalin javalin;

    public Server() {
        javalin = Javalin.create(config -> {
            config.staticFiles.add("web");
            config.jetty.modifyWebSocketServletFactory(factory ->
                    factory.setIdleTimeout(Duration.ofMinutes(10)));
        });

        // Register your endpoints and exception handlers here.
        try {
            // create "kitchens"
            UserDAO myUserDAO = new MySQLUserDAO();
            AuthDAO myAuthDAO = new MySQLAuthDAO();
            GameDAO myGameDAO = new MySQLGameDAO();

            //create customer and then waiter respectively for clear
            ClearService myClearService = new ClearService(myUserDAO, myAuthDAO, myGameDAO);
            ClearHandler myClearHandler = new ClearHandler(myClearService);

            //create customer and waiter for user requests
            UserService myUserService = new UserService(myUserDAO, myAuthDAO);
            UserHandler myUserHandler = new UserHandler(myUserService);

            //create customer and waiter for game requests
            GameService myGameService = new GameService(myAuthDAO, myGameDAO);
            GameHandler myGameHandler = new GameHandler(myGameService);

            //create waiter for websocket
            WebSocketHandler myWebSocketHandler = new WebSocketHandler(myAuthDAO, myGameDAO);

            //instruct restaurant host to send respective requests to right waiter
            javalin.delete("/db", myClearHandler::clear);
            javalin.post("/user", myUserHandler::register);
            javalin.post("/session", myUserHandler::login);
            javalin.delete("/session", myUserHandler::logout);
            javalin.post("/game", myGameHandler::createGame);
            javalin.get("/game", myGameHandler::listGames);
            javalin.put("/game", myGameHandler::joinGame);
            javalin.ws("/ws", ws -> {
                ws.onConnect(myWebSocketHandler);
                ws.onMessage(myWebSocketHandler);
                ws.onClose(myWebSocketHandler);
            });
        }
        catch (DataAccessException dAE) {
            throw new RuntimeException("failed to set up MySQL database", dAE);
        }
    }

    public int run(int desiredPort) {
        javalin.start(desiredPort);
        return javalin.port();
    }

    public void stop() {
        javalin.stop();
    }
}
