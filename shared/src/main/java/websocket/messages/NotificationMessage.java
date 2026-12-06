package websocket.messages;

public class NotificationMessage extends ServerMessage{
    //shelf for error text
    private final String message;

    public NotificationMessage(String message) {
        // always tell parent I'm error
        super(ServerMessageType.NOTIFICATION);
        //put error text on shelf
        this.message = message;
    }

    public String getMessage() {
        return message;
    }
}
