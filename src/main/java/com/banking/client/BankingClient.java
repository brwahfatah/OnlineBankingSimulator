package com.banking.client;

import java.io.*;
import java.net.Socket;
import java.net.ConnectException;

/**
 * Console banking client.
 *
 * Connects to the BankingServer over TCP and provides a professional
 * interactive menu. The client reads server responses until it sees
 * the "END" marker, then prompts for the next command.
 *
 * USAGE
 *   java -cp banking-server.jar com.banking.client.BankingClient [host] [port]
 *   Defaults: localhost 5000
 */
public class BankingClient {

    private static final String DEFAULT_HOST = "localhost";
    private static final int DEFAULT_PORT = 5000;

    private final String host;
    private final int port;

    public BankingClient(String host, int port) {
        this.host = host;
        this.port = port;
    }

    public void start() {
        printBanner();

        try (BufferedReader console = new BufferedReader(new InputStreamReader(System.in))) {
            boolean keepRunning = true;
            while (keepRunning) {
                try {
                    keepRunning = runSession(console);
                } catch (ConnectException e) {
                    System.out.println("\n  [!] Cannot connect to server at " + host + ":" + port);
                    System.out.print("  Retry? (y/n): ");
                    String answer = console.readLine();
                    if (answer == null || !answer.trim().toLowerCase().startsWith("y")) {
                        keepRunning = false;
                    }
                } catch (IOException e) {
                    System.out.println("\n  [!] Connection lost: " + e.getMessage());
                    System.out.print("  Reconnect? (y/n): ");
                    String answer = console.readLine();
                    if (answer == null || !answer.trim().toLowerCase().startsWith("y")) {
                        keepRunning = false;
                    }
                }
            }
        } catch (IOException e) {
            System.err.println("Fatal error: " + e.getMessage());
        }

        System.out.println("\n  Thank you for using Online Banking Simulator.");
        System.out.println("  Goodbye!\n");
    }

    private boolean runSession(BufferedReader console) throws IOException {
        System.out.println("\n  Connecting to " + host + ":" + port + "...");

        try (Socket socket = new Socket(host, port);
             BufferedReader in = new BufferedReader(
                     new InputStreamReader(socket.getInputStream()));
             PrintWriter out = new PrintWriter(
                     new OutputStreamWriter(socket.getOutputStream()), true)) {

            // Read welcome message
            readResponse(in);
            System.out.println("  Connected successfully!\n");

            printMenu();

            while (true) {
                System.out.print("  banking> ");
                String input = console.readLine();

                if (input == null) {
                    // EOF (Ctrl+D / Ctrl+Z)
                    out.println("QUIT");
                    readResponse(in);
                    return false;
                }

                String trimmed = input.trim();
                if (trimmed.isEmpty()) {
                    continue;
                }

                if (trimmed.equalsIgnoreCase("HELP") || trimmed.equals("?")) {
                    printMenu();
                    continue;
                }

                if (trimmed.equalsIgnoreCase("CLEAR")) {
                    // Print enough newlines to "clear" the console
                    System.out.print("\n".repeat(50));
                    printMenu();
                    continue;
                }

                // Send command to server
                out.println(trimmed);

                // Read and display response
                String response = readResponse(in);

                if (trimmed.toUpperCase().startsWith("QUIT")) {
                    return false;
                }

                if (response == null) {
                    System.out.println("\n  [!] Server closed the connection.");
                    System.out.print("  Reconnect? (y/n): ");
                    String answer = console.readLine();
                    return answer != null && answer.trim().toLowerCase().startsWith("y");
                }

                System.out.println();
            }
        }
    }

    /**
     * Read lines from the server until we see END.
     * Displays each line with formatting.
     */
    private String readResponse(BufferedReader in) throws IOException {
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = in.readLine()) != null) {
            if (line.equals("END")) {
                break;
            }
            if (line.startsWith("OK ")) {
                System.out.println("  ✓ " + line.substring(3));
            } else if (line.startsWith("ERROR ")) {
                System.out.println("  ✗ ERROR: " + line.substring(6));
            } else if (line.startsWith("WELCOME ")) {
                System.out.println("  " + line.substring(8));
            } else {
                System.out.println("  " + line);
            }
            sb.append(line).append("\n");
        }
        return line == null ? null : sb.toString();
    }

    private void printBanner() {
        System.out.println();
        System.out.println("  ╔═══════════════════════════════════════════════╗");
        System.out.println("  ║                                               ║");
        System.out.println("  ║   Online Banking Transaction Simulator        ║");
        System.out.println("  ║   Client v1.0.0                               ║");
        System.out.println("  ║                                               ║");
        System.out.println("  ╚═══════════════════════════════════════════════╝");
        System.out.println();
    }

    private void printMenu() {
        System.out.println("  ┌─────────────────────────────────────────────┐");
        System.out.println("  │            Available Commands                │");
        System.out.println("  ├─────────────────────────────────────────────┤");
        System.out.println("  │  REGISTER <user> <pass>     - Sign up       │");
        System.out.println("  │  LOGIN    <user> <pass>     - Log in        │");
        System.out.println("  │  LOGOUT                     - Log out       │");
        System.out.println("  ├─────────────────────────────────────────────┤");
        System.out.println("  │  CREATE   <name> <balance>  - New account   │");
        System.out.println("  │  DEPOSIT  <id> <amount>     - Deposit       │");
        System.out.println("  │  WITHDRAW <id> <amount>     - Withdraw      │");
        System.out.println("  │  TRANSFER <from> <to> <amt> - Transfer      │");
        System.out.println("  │  BALANCE  <id>              - Check balance │");
        System.out.println("  │  HISTORY  <id>              - Transactions  │");
        System.out.println("  │  ACCOUNTS                   - My accounts   │");
        System.out.println("  │  HELP                       - Show menu     │");
        System.out.println("  │  QUIT                       - Disconnect    │");
        System.out.println("  └─────────────────────────────────────────────┘");
        System.out.println();
    }

    public static void main(String[] args) {
        String host = DEFAULT_HOST;
        int port = DEFAULT_PORT;

        if (args.length > 0) host = args[0];
        if (args.length > 1) {
            try {
                port = Integer.parseInt(args[1]);
            } catch (NumberFormatException e) {
                System.err.println("Invalid port: " + args[1]);
                System.exit(1);
            }
        }

        new BankingClient(host, port).start();
    }
}
