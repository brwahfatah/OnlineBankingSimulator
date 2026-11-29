package com.banking.protocol;

import com.banking.exception.BankingException;
import com.banking.model.Account;
import com.banking.model.Transaction;
import com.banking.model.User;
import com.banking.service.AuthService;
import com.banking.service.BankingService;
import com.banking.util.MoneyUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.logging.Logger;

public class CommandParser {

    private static final Logger LOG = Logger.getLogger(CommandParser.class.getName());

    private final BankingService service;
    private final AuthService authService;

    private int authenticatedUserId = -1;
    private String authenticatedUsername = null;

    public CommandParser(BankingService service, AuthService authService) {
        this.service = service;
        this.authService = authService;
    }

    public boolean isAuthenticated() {
        return authenticatedUserId > 0;
    }

    public int getAuthenticatedUserId() {
        return authenticatedUserId;
    }

    public String getAuthenticatedUsername() {
        return authenticatedUsername;
    }

    public String execute(String line) {
        if (line == null || line.isBlank()) {
            return Response.error("Empty command");
        }

        String[] parts = line.trim().split("\\s+");
        String command = parts[0].toUpperCase();

        try {
            return switch (command) {
                case "REGISTER" -> handleRegister(parts);
                case "LOGIN"    -> handleLogin(parts);
                case "LOGOUT"   -> handleLogout();
                case "QUIT"     -> null;
                default         -> handleBankingCommand(command, parts);
            };
        } catch (BankingException e) {
            return Response.error(e.getMessage());
        } catch (NumberFormatException e) {
            return Response.error("Invalid number format: " + e.getMessage());
        } catch (Exception e) {
            LOG.warning("Unexpected error processing command: " + e.getMessage());
            return Response.error("Internal server error");
        }
    }

    // ── Auth commands ────────────────────────────────────────────

    private String handleRegister(String[] parts) throws BankingException {
        if (parts.length < 3) {
            return Response.error("Usage: REGISTER <username> <password>");
        }
        if (isAuthenticated()) {
            return Response.error("Already logged in as " + authenticatedUsername + ". LOGOUT first.");
        }
        String username = parts[1];
        String password = parts[2];

        User user = authService.register(username, password);
        return Response.ok(String.format(
                "Registration successful\n" +
                "  User ID  : %d\n" +
                "  Username : %s\n" +
                "  Please LOGIN to continue.",
                user.getId(), user.getUsername()));
    }

    private String handleLogin(String[] parts) throws BankingException {
        if (parts.length < 3) {
            return Response.error("Usage: LOGIN <username> <password>");
        }
        if (isAuthenticated()) {
            return Response.error("Already logged in as " + authenticatedUsername + ". LOGOUT first.");
        }
        String username = parts[1];
        String password = parts[2];

        User user = authService.login(username, password);
        authenticatedUserId = user.getId();
        authenticatedUsername = user.getUsername();
        return Response.ok(String.format(
                "Login successful\n" +
                "  Welcome, %s! (User ID: %d)",
                user.getUsername(), user.getId()));
    }

    private String handleLogout() {
        if (!isAuthenticated()) {
            return Response.error("Not logged in");
        }
        String name = authenticatedUsername;
        authenticatedUserId = -1;
        authenticatedUsername = null;
        return Response.ok("Logged out successfully. Goodbye, " + name + "!");
    }

    // ── Banking commands (require authentication) ────────────────

    private String handleBankingCommand(String command, String[] parts)
            throws BankingException {
        if (!isAuthenticated()) {
            return Response.error("Not authenticated. Please REGISTER or LOGIN first.");
        }

        return switch (command) {
            case "CREATE"   -> handleCreate(parts);
            case "DEPOSIT"  -> handleDeposit(parts);
            case "WITHDRAW" -> handleWithdraw(parts);
            case "TRANSFER" -> handleTransfer(parts);
            case "BALANCE"  -> handleBalance(parts);
            case "HISTORY"  -> handleHistory(parts);
            case "ACCOUNTS" -> handleAccounts();
            default         -> Response.error("Unknown command: " + command);
        };
    }

    private String handleCreate(String[] parts) throws BankingException {
        if (parts.length < 3) {
            return Response.error("Usage: CREATE <name> <initial_balance>");
        }
        String name = parts[1];
        BigDecimal balance = parseAmount(parts[2]);

        Account account = service.createAccount(name, balance, authenticatedUserId);
        return Response.ok(String.format(
                "Account created successfully\n" +
                "  Account ID : %d\n" +
                "  Name       : %s\n" +
                "  Balance    : %s\n" +
                "  Owner      : %s",
                account.getId(), account.getName(),
                MoneyUtils.format(account.getBalance()),
                authenticatedUsername));
    }

    private String handleDeposit(String[] parts) throws BankingException {
        if (parts.length < 3) {
            return Response.error("Usage: DEPOSIT <account_id> <amount>");
        }
        int accountId = parseAccountId(parts[1]);
        BigDecimal amount = parseAmount(parts[2]);

        service.verifyOwnership(accountId, authenticatedUserId);
        int txnId = service.deposit(accountId, amount);
        Account acct = service.getBalance(accountId);
        return Response.ok(String.format(
                "Deposit successful\n" +
                "  Transaction ID : %d\n" +
                "  Amount         : +%s\n" +
                "  New Balance    : %s",
                txnId, MoneyUtils.format(amount),
                MoneyUtils.format(acct.getBalance())));
    }

    private String handleWithdraw(String[] parts) throws BankingException {
        if (parts.length < 3) {
            return Response.error("Usage: WITHDRAW <account_id> <amount>");
        }
        int accountId = parseAccountId(parts[1]);
        BigDecimal amount = parseAmount(parts[2]);

        service.verifyOwnership(accountId, authenticatedUserId);
        int txnId = service.withdraw(accountId, amount);
        Account acct = service.getBalance(accountId);
        return Response.ok(String.format(
                "Withdrawal successful\n" +
                "  Transaction ID : %d\n" +
                "  Amount         : -%s\n" +
                "  New Balance    : %s",
                txnId, MoneyUtils.format(amount),
                MoneyUtils.format(acct.getBalance())));
    }

    private String handleTransfer(String[] parts) throws BankingException {
        if (parts.length < 4) {
            return Response.error("Usage: TRANSFER <from_id> <to_id> <amount>");
        }
        int fromId = parseAccountId(parts[1]);
        int toId = parseAccountId(parts[2]);
        BigDecimal amount = parseAmount(parts[3]);

        service.verifyOwnership(fromId, authenticatedUserId);
        int txnId = service.transfer(fromId, toId, amount);
        Account sender = service.getBalance(fromId);
        Account receiver = service.getBalance(toId);
        return Response.ok(String.format(
                "Transfer successful\n" +
                "  Transaction ID    : %d\n" +
                "  Amount            : %s\n" +
                "  Sender Balance    : %s\n" +
                "  Receiver Balance  : %s",
                txnId, MoneyUtils.format(amount),
                MoneyUtils.format(sender.getBalance()),
                MoneyUtils.format(receiver.getBalance())));
    }

    private String handleBalance(String[] parts) throws BankingException {
        if (parts.length < 2) {
            return Response.error("Usage: BALANCE <account_id>");
        }
        int accountId = parseAccountId(parts[1]);

        service.verifyOwnership(accountId, authenticatedUserId);
        Account acct = service.getBalance(accountId);
        return Response.ok(String.format(
                "Account Balance\n" +
                "  Account ID : %d\n" +
                "  Name       : %s\n" +
                "  Balance    : %s",
                acct.getId(), acct.getName(),
                MoneyUtils.format(acct.getBalance())));
    }

    private String handleHistory(String[] parts) throws BankingException {
        if (parts.length < 2) {
            return Response.error("Usage: HISTORY <account_id>");
        }
        int accountId = parseAccountId(parts[1]);

        service.verifyOwnership(accountId, authenticatedUserId);
        Account acct = service.getBalance(accountId);
        List<Transaction> history = service.getHistory(accountId);

        StringBuilder sb = new StringBuilder();
        sb.append(String.format("Transaction History for %s (Account #%d)\n",
                acct.getName(), acct.getId()));
        sb.append(String.format("  Current Balance: %s\n",
                MoneyUtils.format(acct.getBalance())));
        sb.append("  ───────────────────────────────────────────────\n");

        if (history.isEmpty()) {
            sb.append("  No transactions found.");
        } else {
            for (Transaction txn : history) {
                sb.append("  ").append(txn.toString()).append("\n");
            }
            sb.append("  ───────────────────────────────────────────────\n");
            sb.append(String.format("  Total transactions: %d", history.size()));
        }

        return Response.ok("Transaction History", sb.toString());
    }

    private String handleAccounts() throws BankingException {
        List<Account> accounts = service.getAccountsByOwner(authenticatedUserId);

        if (accounts.isEmpty()) {
            return Response.ok("You have no accounts. Use CREATE <name> <balance> to open one.");
        }

        StringBuilder sb = new StringBuilder();
        sb.append(String.format("Accounts for %s\n", authenticatedUsername));
        sb.append("  ───────────────────────────────────────────────\n");
        for (Account acct : accounts) {
            sb.append(String.format("  #%d  %-20s  %s\n",
                    acct.getId(), acct.getName(),
                    MoneyUtils.format(acct.getBalance())));
        }
        sb.append("  ───────────────────────────────────────────────\n");
        sb.append(String.format("  Total accounts: %d", accounts.size()));

        return Response.ok("Your Accounts", sb.toString());
    }

    // ── Parsing helpers ──────────────────────────────────────────

    private int parseAccountId(String s) throws BankingException {
        try {
            int id = Integer.parseInt(s);
            if (id <= 0) {
                throw new BankingException("Account ID must be a positive integer");
            }
            return id;
        } catch (NumberFormatException e) {
            throw new BankingException("Invalid account ID: " + s);
        }
    }

    private BigDecimal parseAmount(String s) throws BankingException {
        try {
            return MoneyUtils.parse(s);
        } catch (NumberFormatException e) {
            throw new BankingException("Invalid amount: " + s);
        }
    }
}
