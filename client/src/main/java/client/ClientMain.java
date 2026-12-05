package client;

import chess.*;

import java.util.Scanner;

public class ClientMain {
    public static void main(String[] args) {
        System.out.println("♕ Welcome 240 Chess Client");
        Scanner scanner = new Scanner(System.in);
        String input = "";
        ChessClient client = new ChessClient (8080);
        while (!input.equals("quit")){
            switch (client.getState()) {
                case LOGGED_OUT -> System.out.print("[LOGGED_OUT or NOT_REGISTERED]>>> ");
                case LOGGED_IN -> System.out.print("[LOGGED_IN]>>> ");
                case IN_GAME -> System.out.print("[IN_GAME]>>> ");
            }
            input = scanner.nextLine();
            System.out.println(client.eval(input));
        }
    }
}
