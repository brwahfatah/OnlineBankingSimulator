package com.banking;

import com.banking.database.DatabaseManager;
import com.banking.exception.BankingException;
import com.banking.model.Account;
import com.banking.model.User;
import com.banking.protocol.CommandParser;
import com.banking.service.AuthService;
import com.banking.service.BankingService;
import com.banking.util.PasswordUtils;

import org.junit.jupiter.api.*;

import java.io.File;
import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class AuthenticationTest {

    private static final String TEST_DB = "test_auth.db";
    private static DatabaseManager db;
    private static AuthService authService;
    private static BankingService bankingService;

    @BeforeAll
    static void setUp() throws Exception {
        new File(TEST_DB).delete();
        db = new DatabaseManager(TEST_DB);
        db.initialise();
        authService = new AuthService(db);
        bankingService = new BankingService(db);
    }

    @AfterAll
    static void tearDown() {
        db.shutdown();
        new File(TEST_DB).delete();
        new File(TEST_DB + "-wal").delete();
        new File(TEST_DB + "-shm").delete();
    }

    // ── Password hashing ─────────────────────────────────────────

    @Test
    @Order(1)
    void passwordHash_shouldNotStorePlaintext() {
        String password = "mySecretPassword";
        String hash = PasswordUtils.hash(password);
        assertNotEquals(password, hash, "Hash must differ from plaintext");
        assertTrue(hash.contains(":"), "Hash should contain salt:hash separator");
    }

    @Test
    @Order(2)
    void passwordVerify_shouldMatchCorrectPassword() {
        String password = "testPassword123";
        String hash = PasswordUtils.hash(password);
        assertTrue(PasswordUtils.verify(password, hash), "Should verify correct password");
    }

    @Test
    @Order(3)
    void passwordVerify_shouldRejectWrongPassword() {
        String hash = PasswordUtils.hash("correctPassword");
        assertFalse(PasswordUtils.verify("wrongPassword", hash), "Should reject wrong password");
    }

    @Test
    @Order(4)
    void passwordHash_shouldProduceUniqueSalts() {
        String hash1 = PasswordUtils.hash("samePassword");
        String hash2 = PasswordUtils.hash("samePassword");
        assertNotEquals(hash1, hash2, "Same password should produce different hashes (different salts)");
    }

    // ── Registration ─────────────────────────────────────────────

    @Test
    @Order(10)
    void register_validCredentials_shouldSucceed() throws Exception {
        User user = authService.register("alice", "password123");
        assertEquals(1, user.getId());
        assertEquals("alice", user.getUsername());
        assertTrue(user.getCreatedAt() > 0, "Should have creation timestamp");
    }

    @Test
    @Order(11)
    void register_duplicateUsername_shouldFail() throws Exception {
        authService.register("bob", "password123");
        BankingException ex = assertThrows(BankingException.class, () ->
                authService.register("bob", "anotherPass123"));
        assertTrue(ex.getMessage().contains("already taken"));
    }

    @Test
    @Order(12)
    void register_shortUsername_shouldFail() {
        assertThrows(BankingException.class, () ->
                authService.register("ab", "password123"));
    }

    @Test
    @Order(13)
    void register_emptyUsername_shouldFail() {
        assertThrows(BankingException.class, () ->
                authService.register("", "password123"));
    }

    @Test
    @Order(14)
    void register_invalidCharsInUsername_shouldFail() {
        assertThrows(BankingException.class, () ->
                authService.register("bad user!", "password123"));
    }

    @Test
    @Order(15)
    void register_shortPassword_shouldFail() {
        assertThrows(BankingException.class, () ->
                authService.register("shortpw", "12345"));
    }

    @Test
    @Order(16)
    void register_emptyPassword_shouldFail() {
        assertThrows(BankingException.class, () ->
                authService.register("nopw", ""));
    }

    // ── Login ────────────────────────────────────────────────────

    @Test
    @Order(20)
    void login_validCredentials_shouldSucceed() throws Exception {
        authService.register("carol", "securePass1");
        User user = authService.login("carol", "securePass1");
        assertEquals("carol", user.getUsername());
        assertTrue(user.getId() > 0);
    }

    @Test
    @Order(21)
    void login_wrongPassword_shouldFail() throws Exception {
        authService.register("dave", "password123");
        BankingException ex = assertThrows(BankingException.class, () ->
                authService.login("dave", "wrongpass"));
        assertTrue(ex.getMessage().contains("Invalid username or password"));
    }

    @Test
    @Order(22)
    void login_nonexistentUser_shouldFail() {
        BankingException ex = assertThrows(BankingException.class, () ->
                authService.login("nobody", "password123"));
        assertTrue(ex.getMessage().contains("Invalid username or password"));
    }

    // ── CommandParser session state ──────────────────────────────

    @Test
    @Order(30)
    void parser_bankingCommandsBeforeLogin_shouldFail() throws Exception {
        CommandParser parser = new CommandParser(bankingService, authService);
        assertFalse(parser.isAuthenticated());

        String resp = parser.execute("CREATE Test 100");
        assertTrue(resp.contains("ERROR"));
        assertTrue(resp.contains("Not authenticated"));
    }

    @Test
    @Order(31)
    void parser_registerLoginLogout_sessionFlow() throws Exception {
        CommandParser parser = new CommandParser(bankingService, authService);

        String regResp = parser.execute("REGISTER sessionuser session123");
        assertTrue(regResp.contains("OK"));
        assertFalse(parser.isAuthenticated(), "REGISTER should not auto-login");

        String loginResp = parser.execute("LOGIN sessionuser session123");
        assertTrue(loginResp.contains("OK"));
        assertTrue(parser.isAuthenticated(), "Should be authenticated after LOGIN");
        assertEquals("sessionuser", parser.getAuthenticatedUsername());

        String logoutResp = parser.execute("LOGOUT");
        assertTrue(logoutResp.contains("OK"));
        assertFalse(parser.isAuthenticated(), "Should not be authenticated after LOGOUT");
    }

    @Test
    @Order(32)
    void parser_doubleLogin_shouldFail() throws Exception {
        CommandParser parser = new CommandParser(bankingService, authService);
        authService.register("doublelogin", "password123");
        parser.execute("LOGIN doublelogin password123");
        assertTrue(parser.isAuthenticated());

        String resp = parser.execute("LOGIN doublelogin password123");
        assertTrue(resp.contains("ERROR"));
        assertTrue(resp.contains("Already logged in"));
    }

    @Test
    @Order(33)
    void parser_logoutWithoutLogin_shouldFail() {
        CommandParser parser = new CommandParser(bankingService, authService);
        String resp = parser.execute("LOGOUT");
        assertTrue(resp.contains("ERROR"));
        assertTrue(resp.contains("Not logged in"));
    }

    // ── Account ownership ────────────────────────────────────────

    @Test
    @Order(40)
    void ownership_accountCreatedByUser_shouldBeOwnedByUser() throws Exception {
        User owner = authService.register("owner1", "password123");
        Account acct = bankingService.createAccount("OwnedAcct", new BigDecimal("500.00"), owner.getId());
        assertEquals(owner.getId(), acct.getOwnerId());
    }

    @Test
    @Order(41)
    void ownership_verifyOwnership_shouldSucceedForOwner() throws Exception {
        User owner = authService.register("owner2", "password123");
        Account acct = bankingService.createAccount("MyAcct", new BigDecimal("100.00"), owner.getId());
        assertDoesNotThrow(() -> bankingService.verifyOwnership(acct.getId(), owner.getId()));
    }

    @Test
    @Order(42)
    void ownership_verifyOwnership_shouldFailForNonOwner() throws Exception {
        User owner = authService.register("owner3", "password123");
        User other = authService.register("other3", "password123");
        Account acct = bankingService.createAccount("Private", new BigDecimal("100.00"), owner.getId());
        BankingException ex = assertThrows(BankingException.class, () ->
                bankingService.verifyOwnership(acct.getId(), other.getId()));
        assertTrue(ex.getMessage().contains("Access denied"));
    }

    @Test
    @Order(43)
    void ownership_listAccountsByOwner_shouldFilterCorrectly() throws Exception {
        User userA = authService.register("lister_a", "password123");
        User userB = authService.register("lister_b", "password123");

        bankingService.createAccount("AcctA1", new BigDecimal("100.00"), userA.getId());
        bankingService.createAccount("AcctA2", new BigDecimal("200.00"), userA.getId());
        bankingService.createAccount("AcctB1", new BigDecimal("300.00"), userB.getId());

        List<Account> userAAccounts = bankingService.getAccountsByOwner(userA.getId());
        assertEquals(2, userAAccounts.size());
        assertTrue(userAAccounts.stream().allMatch(a -> a.getOwnerId() == userA.getId()));

        List<Account> userBAccounts = bankingService.getAccountsByOwner(userB.getId());
        assertEquals(1, userBAccounts.size());
        assertEquals("AcctB1", userBAccounts.get(0).getName());
    }

    // ── Per-connection session isolation ──────────────────────────

    @Test
    @Order(50)
    void sessionIsolation_twoParsersShouldBeIndependent() throws Exception {
        authService.register("isolated1", "password123");
        authService.register("isolated2", "password123");

        CommandParser parser1 = new CommandParser(bankingService, authService);
        CommandParser parser2 = new CommandParser(bankingService, authService);

        parser1.execute("LOGIN isolated1 password123");
        assertTrue(parser1.isAuthenticated());
        assertFalse(parser2.isAuthenticated(), "Parser2 should not be affected by Parser1 login");

        parser2.execute("LOGIN isolated2 password123");
        assertEquals("isolated1", parser1.getAuthenticatedUsername());
        assertEquals("isolated2", parser2.getAuthenticatedUsername());

        parser1.execute("LOGOUT");
        assertFalse(parser1.isAuthenticated());
        assertTrue(parser2.isAuthenticated(), "Parser2 should not be affected by Parser1 logout");
    }
}
