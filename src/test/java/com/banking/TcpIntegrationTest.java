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

    @Test
    @Order(1)
    void fullProtocol_shouldWorkEndToEnd() throws Exception {
        try (Socket socket = new Socket("localhost", serverPort);
             BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
             PrintWriter out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream()), true)) {

            String welcome = readWelcome(in);
            assertTrue(welcome.contains("WELCOME"), "Should receive welcome message");

            // Banking command before login should fail
            String unauthResp = sendCommand(in, out, "CREATE TestAcct 500");
            assertTrue(unauthResp.contains("ERROR"), "Should reject unauthenticated command");
            assertTrue(unauthResp.contains("Not authenticated"), "Should say not authenticated");

            // REGISTER
            String regResp = sendCommand(in, out, "REGISTER testuser secure123");
            assertTrue(regResp.contains("OK"), "REGISTER should succeed");
            assertTrue(regResp.contains("Registration successful"), "Should confirm registration");

            // LOGIN
            String loginResp = sendCommand(in, out, "LOGIN testuser secure123");
            assertTrue(loginResp.contains("OK"), "LOGIN should succeed");
            assertTrue(loginResp.contains("Login successful"), "Should confirm login");

            // CREATE (now authenticated)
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

            // ACCOUNTS
            String accountsResp = sendCommand(in, out, "ACCOUNTS");
            assertTrue(accountsResp.contains("OK"), "ACCOUNTS should succeed");
            assertTrue(accountsResp.contains("John"), "Should list John's account");

            // ERROR: insufficient funds
            String errorResp = sendCommand(in, out, "WITHDRAW 1 999999");
            assertTrue(errorResp.contains("ERROR"), "Should return error for insufficient funds");

            // ERROR: unknown command
            String errorResp3 = sendCommand(in, out, "INVALID");
            assertTrue(errorResp3.contains("ERROR"), "Should return error for unknown command");

            // LOGOUT
            String logoutResp = sendCommand(in, out, "LOGOUT");
            assertTrue(logoutResp.contains("OK"), "LOGOUT should succeed");

            // Banking command after logout should fail
            String postLogoutResp = sendCommand(in, out, "BALANCE 1");
            assertTrue(postLogoutResp.contains("ERROR"), "Should reject after logout");

            // QUIT
            String quitResp = sendCommand(in, out, "QUIT");
            assertTrue(quitResp.contains("OK"), "QUIT should return OK");
        }
    }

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

                    String regResp = sendCommand(in, out,
                            "REGISTER mclient" + clientNum + " password123");
                    if (!regResp.contains("OK")) return false;

                    String loginResp = sendCommand(in, out,
                            "LOGIN mclient" + clientNum + " password123");
                    if (!loginResp.contains("OK")) return false;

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

    @Test
    @Order(3)
    void wrongPassword_shouldFailLogin() throws Exception {
        try (Socket socket = new Socket("localhost", serverPort);
             BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
             PrintWriter out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream()), true)) {

            readWelcome(in);

            sendCommand(in, out, "REGISTER wrongpwuser password123");

            String resp = sendCommand(in, out, "LOGIN wrongpwuser wrongpass");
            assertTrue(resp.contains("ERROR"), "Should reject wrong password");
            assertTrue(resp.contains("Invalid username or password"), "Should give generic error");

            sendCommand(in, out, "QUIT");
        }
    }

    @Test
    @Order(4)
    void ownershipEnforcement_shouldBlockOtherUsers() throws Exception {
        try (Socket socket1 = new Socket("localhost", serverPort);
             BufferedReader in1 = new BufferedReader(new InputStreamReader(socket1.getInputStream()));
             PrintWriter out1 = new PrintWriter(new OutputStreamWriter(socket1.getOutputStream()), true);
             Socket socket2 = new Socket("localhost", serverPort);
             BufferedReader in2 = new BufferedReader(new InputStreamReader(socket2.getInputStream()));
             PrintWriter out2 = new PrintWriter(new OutputStreamWriter(socket2.getOutputStream()), true)) {

            readWelcome(in1);
            readWelcome(in2);

            sendCommand(in1, out1, "REGISTER owneruser1 password123");
            sendCommand(in1, out1, "LOGIN owneruser1 password123");
            String createResp = sendCommand(in1, out1, "CREATE OwnerAcct 1000");
            assertTrue(createResp.contains("OK"), "User1 should create account");

            // Extract account ID
            String[] lines = createResp.split("\n");
            int accountId = -1;
            for (String line : lines) {
                if (line.contains("Account ID")) {
                    String idStr = line.replaceAll("[^0-9]", "");
                    accountId = Integer.parseInt(idStr);
                    break;
                }
            }
            assertTrue(accountId > 0, "Should have extracted account ID");

            sendCommand(in2, out2, "REGISTER owneruser2 password123");
            sendCommand(in2, out2, "LOGIN owneruser2 password123");

            String balResp = sendCommand(in2, out2, "BALANCE " + accountId);
            assertTrue(balResp.contains("ERROR"), "User2 should not access User1's account");
            assertTrue(balResp.contains("Access denied"), "Should say access denied");

            String depResp = sendCommand(in2, out2, "DEPOSIT " + accountId + " 100");
            assertTrue(depResp.contains("ERROR"), "User2 should not deposit to User1's account");

            sendCommand(in1, out1, "QUIT");
            sendCommand(in2, out2, "QUIT");
        }
    }
}
