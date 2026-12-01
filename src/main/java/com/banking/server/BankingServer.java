package com.banking.server;

import com.banking.database.DatabaseManager;
import com.banking.service.AuthService;
import com.banking.service.BankingService;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import java.util.logging.Logger;

public class BankingServer {

    private static final Logger LOG = Logger.getLogger(BankingServer.class.getName());

    private static final int DEFAULT_PORT = 5000;
    private static final String DB_FILE = "banking.db";

    private final int port;
    private final DatabaseManager db;
    private final BankingService service;
    private final AuthService authService;
    private final ExecutorService threadPool;
    private final AtomicInteger clientCounter = new AtomicInteger(0);

    private ServerSocket serverSocket;
    private volatile boolean running = false;

    public BankingServer(int port) {
        this.port = port;
        this.db = new DatabaseManager(DB_FILE);
        this.service = new BankingService(db);
        this.authService = new AuthService(db);
        this.threadPool = Executors.newCachedThreadPool();
    }

    public BankingServer(int port, DatabaseManager db) {
        this.port = port;
        this.db = db;
        this.service = new BankingService(db);
        this.authService = new AuthService(db);
        this.threadPool = Executors.newCachedThreadPool();
    }

    public void start() throws Exception {
        db.initialise();

        serverSocket = new ServerSocket(port);
        running = true;

        printBanner();
        LOG.info("Server listening on port " + port);
      
        //CTRL C
        Runtime.getRuntime().addShutdownHook(new Thread(this::shutdown,
                "shutdown-hook"));

        while (running) {
            try {
                Socket clientSocket = serverSocket.accept();
                int clientId = clientCounter.incrementAndGet();
                threadPool.submit(new ClientHandler(
                        clientSocket, service, authService, clientId));
            } catch (IOException e) {
                if (running) {
                    LOG.log(Level.WARNING, "Error accepting connection", e);
                }
            }
        }
    }

    public void shutdown() {
        if (!running) return;
        running = false;

        LOG.info("Shutting down server...");

        try {
            if (serverSocket != null && !serverSocket.isClosed()) {
                serverSocket.close();
            }
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Error closing server socket", e);
        }

        threadPool.shutdown();
        try {
            if (!threadPool.awaitTermination(10, TimeUnit.SECONDS)) {
                threadPool.shutdownNow();
            }
        } catch (InterruptedException e) {
            threadPool.shutdownNow();
            Thread.currentThread().interrupt();
        }

        db.shutdown();
        LOG.info("Server stopped.");
    }

    public int getPort() {
        return serverSocket != null ? serverSocket.getLocalPort() : port;
    }

    public boolean isRunning() {
        return running;
    }

    public BankingService getService() {
        return service;
    }

    public AuthService getAuthService() {
        return authService;
    }

    private void printBanner() {
        System.out.println();
        System.out.println("╔═══════════════════════════════════════════════╗");
        System.out.println("║                                               ║");
        System.out.println("║   Online Banking Transaction Simulator        ║");
        System.out.println("║   Server v2.0.0 (with Authentication)         ║");
        System.out.println("║                                               ║");
        System.out.println("║   Port     : " + port + "                              ║");
        System.out.println("║   Database : " + DB_FILE + "                       ║");
        System.out.println("║                                               ║");
        System.out.println("║   Press Ctrl+C to stop the server             ║");
        System.out.println("║                                               ║");
        System.out.println("╚═══════════════════════════════════════════════╝");
        System.out.println();
    }

    public static void main(String[] args) {
        int port = DEFAULT_PORT;
        if (args.length > 0) {
            try {
                port = Integer.parseInt(args[0]);
            } catch (NumberFormatException e) {
                System.err.println("Invalid port: " + args[0]);
                System.exit(1);
            }
        }

        try {
            new BankingServer(port).start();
        } catch (Exception e) {
            LOG.log(Level.SEVERE, "Server failed to start", e);
            System.exit(1);
        }
    }
}
