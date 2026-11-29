package com.banking.server;

import com.banking.protocol.CommandParser;

import java.io.*;
import java.net.Socket;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Handles a single client's TCP session.
 *
 * Each connected client gets its own ClientHandler running in a thread
 * from the ExecutorService pool. It reads lines from the socket, passes
 * them to CommandParser, and writes the response back.
 *
 * The session ends when the client sends QUIT, disconnects, or an
 * unrecoverable I/O error occurs.
 */
public class ClientHandler implements Runnable {

    private static final Logger LOG = Logger.getLogger(ClientHandler.class.getName());

    private final Socket socket;
    private final CommandParser parser;
    private final int clientId;

    public ClientHandler(Socket socket, CommandParser parser, int clientId) {
        this.socket = socket;
        this.parser = parser;
        this.clientId = clientId;
    }

    @Override
    public void run() {
        String clientAddr = socket.getRemoteSocketAddress().toString();
        LOG.info(String.format("[Client#%d] Connected from %s", clientId, clientAddr));

        try (BufferedReader in = new BufferedReader(
                     new InputStreamReader(socket.getInputStream()));
             PrintWriter out = new PrintWriter(
                     new OutputStreamWriter(socket.getOutputStream()), true)) {

            out.println("WELCOME Online Banking Server v1.0.0");
            out.println("Type commands or QUIT to disconnect.");
            out.println("END");

            String line;
            while ((line = in.readLine()) != null) {
                String trimmed = line.trim();
                if (trimmed.isEmpty()) {
                    continue;
                }

                LOG.info(String.format("[Client#%d] >> %s", clientId, trimmed));

                String response = parser.execute(trimmed);
                if (response == null) {
                    // QUIT command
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
}
