package com.banking.server;

import com.banking.protocol.CommandParser;
import com.banking.service.AuthService;
import com.banking.service.BankingService;

import java.io.*;
import java.net.Socket;
import java.util.logging.Level;
import java.util.logging.Logger;

public class ClientHandler implements Runnable {

    private static final Logger LOG = Logger.getLogger(ClientHandler.class.getName());

    private final Socket socket;
    private final BankingService bankingService;
    private final AuthService authService;
    private final int clientId;

    public ClientHandler(Socket socket, BankingService bankingService,
                         AuthService authService, int clientId) {
        this.socket = socket;
        this.bankingService = bankingService;
        this.authService = authService;
        this.clientId = clientId;
    }

    @Override
    public void run() {
        String clientAddr = socket.getRemoteSocketAddress().toString();
        LOG.info(String.format("[Client#%d] Connected from %s", clientId, clientAddr));

        CommandParser parser = new CommandParser(bankingService, authService);

        try (BufferedReader in = new BufferedReader(
                     new InputStreamReader(socket.getInputStream()));
             PrintWriter out = new PrintWriter(
                     new OutputStreamWriter(socket.getOutputStream()), true)) {

            out.println("WELCOME Online Banking Server v2.0.0");
            out.println("Please REGISTER or LOGIN to continue.");
            out.println("END");

            String line;
            while ((line = in.readLine()) != null) {
                String trimmed = line.trim();
                if (trimmed.isEmpty()) {
                    continue;
                }

                LOG.info(String.format("[Client#%d] >> %s", clientId,
                        maskPassword(trimmed)));

                String response = parser.execute(trimmed);
                if (response == null) {
                    out.println("OK Goodbye!");
                    out.println("END");
                    LOG.info(String.format("[Client#%d] Disconnected (QUIT)", clientId));
                    return;
                }

                out.println(response);
                LOG.fine(String.format("[Client#%d] << %s",
                        clientId, response.replace("\n", " | ")));
            }

            LOG.info(String.format("[Client#%d] Disconnected (connection closed)", clientId));

        } catch (IOException e) {
            LOG.log(Level.WARNING,
                    String.format("[Client#%d] I/O error: %s", clientId, e.getMessage()));
        } finally {
            try {
                socket.close();
            } catch (IOException e) {
                LOG.log(Level.FINE, "Error closing socket", e);
            }
        }
    }

    private String maskPassword(String input) {
        String upper = input.trim().toUpperCase();
        if (upper.startsWith("REGISTER ") || upper.startsWith("LOGIN ")) {
            String[] parts = input.trim().split("\\s+");
            if (parts.length >= 3) {
                return parts[0] + " " + parts[1] + " ****";
            }
        }
        return input;
    }
}
