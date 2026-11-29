package com.banking;

import com.banking.database.DatabaseManager;
import com.banking.server.BankingServer;

import org.junit.jupiter.api.*;

import java.io.*;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration test — starts a real server, connects real TCP clients,
 * and verifies the full command protocol works end to end.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class TcpIntegrationTest {

    private static final String TEST_DB = "test_tcp.db";
    private static DatabaseManager db;
    private static BankingServer server;
    private static int serverPort;
    private static Thread serverThread;

    @BeforeAll
    static void setUp() throws Exception {
        new File(TEST_DB).delete();
        db = new DatabaseManager(TEST_DB);
        // Use port 0 for auto-assignment (avoids port conflicts)
        server = new BankingServer(0, db);

        serverThread = new Thread(() -> {
            try {
                server.start();
            } catch (Exception e) {
                if (server.isRunning()) {
                    e.printStackTrace();
                }
            }
        });
        serverThread.setDaemon(true);
        serverThread.start();

        // Wait for server to be ready
        Thread.sleep(1000);
        serverPort = server.getPort();
    }

    @AfterAll
    static void tearDown() {
        server.shutdown();
        new File(TEST_DB).delete();
        new File(TEST_DB + "-wal").delete();
        new File(TEST_DB + "-shm").delete();
    }

    // ── Helper: send a command and read the full response ────────

    private static String sendCommand(BufferedReader in, PrintWriter out, String command) throws IOException {
        out.println(command);
        StringBuilder response = new StringBuilder();
        String line;
        while ((line = in.readLine()) != null) {
            if (line.equals("END")) break;
            response.append(line).append("\n");
        }
        return response.toString().trim();
    }

    private static String readWelcome(BufferedReader in) throws IOException {
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = in.readLine()) != null) {
            if (line.equals("END")) break;
            sb.append(line).append("\n");
        }
        return sb.toString().trim();
    }

    // ── Test full command protocol ────────────────────────────────

    @Test
    @Order(1)
    void fullProtocol_shouldWorkEndToEnd() throws Exception {
        try (Socket socket = new Socket("localhost", serverPort);
             BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
             PrintWriter out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream()), true)) {

            // Read welcome message
            String welcome = readWelcome(in);
            assertTrue(welcome.contains("WELCOME"), "Should receive welcome message");

            // CREATE
            String createResp = sendCommand(in, out, "CREATE John 500");
            assertTrue(createResp.contains("OK"), "CREATE should succeed");
            assertTrue(createResp.contains("John"), "Should contain name");
            assertTrue(createResp.contains("500.00"), "Should contain balance");

            // CREATE second account
            String create2 = sendCommand(in, out, "CREATE Jane 1000");
            assertTrue(create2.contains("OK"), "Second CREATE should succeed");

            // DEPOSIT
            String depositResp = sendCommand(in, out, "DEPOSIT 1 200");
            assertTrue(depositResp.contains("OK"), "DEPOSIT should succeed");
            assertTrue(depositResp.contains("200.00"), "Should show deposit amount");

            // BALANCE
            String balanceResp = sendCommand(in, out, "BALANCE 1");
            assertTrue(balanceResp.contains("OK"), "BALANCE should succeed");
            assertTrue(balanceResp.contains("700.00"), "Balance should be 700.00");

            // WITHDRAW
            String withdrawResp = sendCommand(in, out, "WITHDRAW 1 100");
            assertTrue(withdrawResp.contains("OK"), "WITHDRAW should succeed");

            // TRANSFER
            String transferResp = sendCommand(in, out, "TRANSFER 1 2 50");
            assertTrue(transferResp.contains("OK"), "TRANSFER should succeed");

            // HISTORY
            String historyResp = sendCommand(in, out, "HISTORY 1");
            assertTrue(historyResp.contains("OK"), "HISTORY should succeed");
            assertTrue(historyResp.contains("Transaction History"), "Should show history header");

            // ERROR: insufficient funds
            String errorResp = sendCommand(in, out, "WITHDRAW 1 999999");
            assertTrue(errorResp.contains("ERROR"), "Should return error for insufficient funds");

            // ERROR: invalid account
            String errorResp2 = sendCommand(in, out, "BALANCE 999");
            assertTrue(errorResp2.contains("ERROR"), "Should return error for missing account");

            // ERROR: unknown command
            String errorResp3 = sendCommand(in, out, "INVALID");
            assertTrue(errorResp3.contains("ERROR"), "Should return error for unknown command");

            // QUIT
            String quitResp = sendCommand(in, out, "QUIT");
            assertTrue(quitResp.contains("OK"), "QUIT should return OK");
        }
    }

    // ── Test multiple simultaneous clients ────────────────────────

    @Test
    @Order(2)
    void multipleClients_shouldWorkSimultaneously() throws Exception {
        int numClients = 5;
        ExecutorService pool = Executors.newFixedThreadPool(numClients);
        List<Future<Boolean>> futures = new ArrayList<>();

        for (int i = 0; i < numClients; i++) {
            final int clientNum = i;
            futures.add(pool.submit(() -> {
                try (Socket socket = new Socket("localhost", serverPort);
                     BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
                     PrintWriter out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream()), true)) {

                    readWelcome(in);

                    String resp = sendCommand(in, out,
                            "CREATE Client" + clientNum + " 100");
                    if (!resp.contains("OK")) return false;

                    resp = sendCommand(in, out, "QUIT");
                    return resp.contains("OK");
                }
            }));
        }

        for (Future<Boolean> f : futures) {
            assertTrue(f.get(10, TimeUnit.SECONDS), "Each client should complete successfully");
        }
        pool.shutdown();
    }
}
