package websocket.messages;

public class ErrorMessage extends ServerMessage{
    //shelf for error text
    private final String errorMessage;

    public ErrorMessage(String errorMessage) {
        // always tell parent I'm error
        super(ServerMessage.ServerMessageType.ERROR);
        //put error text on shelf
        this.errorMessage = errorMessage;
    }

    public String getErrorMessage() {
        return errorMessage;
    }
}
