package server;

import org.eclipse.jetty.websocket.api.Session;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Map;

public class ConnectionManager {

    private final Map<Integer, Set<Session>> connections = new ConcurrentHashMap<>();

}
