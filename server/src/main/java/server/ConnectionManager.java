package server;

import org.eclipse.jetty.websocket.api.Session;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Map;

public class ConnectionManager {

    private final Map<Integer, Set<Session>> connections = new ConcurrentHashMap<>();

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

}
