package com.example.multichat.client;

public class ClientApplication {
    public static void main(String[] args) {
        if (args.length > 0 && "admin".equalsIgnoreCase(args[0])) {
            AdminWindow.launch();
        } else {
            ChatClientWindow.launch();
        }
    }
}
