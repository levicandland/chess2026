package client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import jakarta.websocket.*;
import websocket.messages.ErrorMessage;
import websocket.messages.LoadGameMessage;
import websocket.messages.NotificationMessage;
import websocket.messages.ServerMessage;

import java.net.URI;

public class WebSocketFacade extends Endpoint {

    public Session session;
    private final Gson gson = new GsonBuilder().enableComplexMapKeySerialization().create();

    public WebSocketFacade(ServerMessageObserver observer) throws Exception {
        URI uri = new URI("ws://localhost:8080/ws");
        WebSocketContainer container = ContainerProvider.getWebSocketContainer();
        this.session = container.connectToServer(this, uri);

        this.session.addMessageHandler(new MessageHandler.Whole<String>() {
            public void onMessage(String message) {
                try {
                    ServerMessage serverMessage = gson.fromJson(message, ServerMessage.class);
                    switch (serverMessage.getServerMessageType()) {
                        case LOAD_GAME -> {
                            LoadGameMessage loadGame = gson.fromJson(message, LoadGameMessage.class);
                            observer.notify(loadGame);
                        }
                        case NOTIFICATION -> {
                            NotificationMessage notification = gson.fromJson(message, NotificationMessage.class);
                            observer.notify(notification);
                        }
                        case ERROR -> {
                            ErrorMessage error = gson.fromJson(message, ErrorMessage.class);
                            observer.notify(error);
                        }
                    }
                }
                catch (Exception e) {
                    System.out.println("message error: " + e.getMessage());
                }
            }
        });
    }

    public void send(String msg) throws Exception {
        this.session.getBasicRemote().sendText(msg);
    }

    @Override
    public void onOpen(Session session, EndpointConfig endpointConfig) {

    }
}
