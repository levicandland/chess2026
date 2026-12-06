package server;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import org.eclipse.jetty.websocket.api.Session;
import websocket.messages.ServerMessage;

import java.io.IOException;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Map;

public class ConnectionManager {

    private final Map<Integer, Set<Session>> connections = new ConcurrentHashMap<>();
    private final Gson gson = new GsonBuilder().enableComplexMapKeySerialization().create();

    public void add (Integer gameID, Session session) {
        //find table at gameID on chart
        Set<Session> table = connections.get(gameID);
        //if not table yet, make a new one and put it on the chart
        if (table == null) {
            table = ConcurrentHashMap.newKeySet();
            connections.put(gameID, table);
        }
        //seat this person on the table
        table.add(session);
    }

    public void remove (Integer gameID, Session session) {
        //find table at gameID on chart
        Set<Session> table = connections.get(gameID);
        //if there's a table...
        if (table != null) {
            //remove this person from the table
            table.remove(session);
        }
    }

    public void broadcast (Integer gameID, Session excludeSession, ServerMessage message) throws IOException {
        //find table at gameID on chart
        Set<Session> table = connections.get(gameID);
        //if not table yet, nothing to say, return
        if (table == null) {
            return;
        }
        // package message
        String json = gson.toJson(message);
        //for each session in table
        for(Session session : table) {
            //except this one
            if (session == excludeSession){
                continue;
            }
            if (!session.isOpen()) {
                continue;
            }
            // pick up the phone and broadcast
            session.getRemote().sendString(json);
        }
    }
}
