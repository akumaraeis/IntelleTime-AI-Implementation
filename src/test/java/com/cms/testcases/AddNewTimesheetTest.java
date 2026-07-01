package com.cms.testcases;

import java.io.IOException;
import java.time.Duration;

import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.testng.annotations.AfterClass;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Parameters;
import org.testng.annotations.Test;
import org.testng.asserts.SoftAssert;

import com.cms.basetest.BaseTest;
import com.cms.utility.Log;
import com.cms.utility.Utility;

import io.restassured.RestAssured;
import io.restassured.response.Response;
import static io.restassured.RestAssured.given;

/**
 * TC_Attendance_01 : Full attendance cycle — Clock In → Break In → Break Out → Clock Out.
 *
 * Assertions per step:
 *   - Login: URL leaves the login page
 *   - Attendance landing: Clock In button is clickable (page loaded)
 *   - Each action: exact success toast message verified via assertEquals
 *   - Cleanup API: HTTP 200 + success:true in JSON body
 */
public class AddNewTimesheetTest extends BaseTest {

    public SoftAssert sf;
    public JavascriptExecutor js;
    public String token;

    // Seconds to wait between each attendance action
    private static final int INTERVAL_SECONDS = 10;

    private static final String BASE_API        = "http://192.168.1.10:8085";
    private static final String LOGIN_URL_FRAG  = "login";

    // Expected toast messages — exact strings the application renders
    private static final String MSG_CLOCK_IN  = "Clock In recorded successfully.";
    private static final String MSG_BREAK_IN  = "Start Break recorded successfully.";
    private static final String MSG_BREAK_OUT = "End Break recorded successfully.";
    private static final String MSG_CLOCK_OUT = "Clock Out recorded successfully.";

    // XPaths that match the exact toast text
    private static final String TOAST_CLOCK_IN  = "//*[contains(text(),'" + MSG_CLOCK_IN  + "')]";
    private static final String TOAST_BREAK_IN  = "//*[contains(text(),'" + MSG_BREAK_IN  + "')]";
    private static final String TOAST_BREAK_OUT = "//*[contains(text(),'" + MSG_BREAK_OUT + "')]";
    private static final String TOAST_CLOCK_OUT = "//*[contains(text(),'" + MSG_CLOCK_OUT + "')]";

    // ── Setup ─────────────────────────────────────────────────────────────────

    @BeforeClass
    @Parameters("browser")
    public void openUrl(String browser) throws IOException {
        initBrowser(browser);
        creatingObject();
        sf = new SoftAssert();
    }

    // ── Cleanup (priority 0) ──────────────────────────────────────────────────

    @Test(priority = 0)
    public static String getToken() {
        RestAssured.baseURI = BASE_API_STATIC;
        Response response = given()
            .header("Content-Type", "application/json")
            .body("{ \"username\": \"AutomationTestUser\", \"password\": \"Test@123\" }")
            .when().post("/api/auth/login/")
            .then().statusCode(200)
            .extract().response();
        String tok = response.jsonPath().getString("data.token");
        org.testng.Assert.assertNotNull(tok,
            "Auth API /api/auth/login/ returned null token — check credentials or server");
        org.testng.Assert.assertFalse(tok.trim().isEmpty(),
            "Auth API returned an empty token");
        Log.info("Token fetched: " + tok);
        return tok;
    }

    /** Wraps the API-base so the static helper above can read it without an instance. */
    private static final String BASE_API_STATIC = "http://192.168.1.10:8085";

    @Test(priority = 1)
    public void DeleteTestUserRecord() throws InterruptedException {
        RestAssured.baseURI = BASE_API;
        Response loginResp = given()
            .header("Content-Type", "application/json")
            .body("{ \"username\": \"AutomationTestUser\", \"password\": \"Test@123\" }")
            .when().post("/api/auth/login/")
            .then().statusCode(200)
            .extract().response();

        token = loginResp.jsonPath().getString("data.token");
        sf.assertNotNull(token, "Cleanup login: token must not be null");
        Log.info("Token fetched for cleanup: " + token);

        Response cleanupResp = given()
            .contentType("application/json")
            .header("Authorization", "Token " + token)
            .when().post(BASE_API + "/api/utils/remove-automation-test-data/")
            .then().statusCode(200)
            .log().all()
            .extract().response();

        // DATA INTEGRITY: cleanup API must report success
        boolean cleanupOk = cleanupResp.jsonPath().getBoolean("success");
        sf.assertTrue(cleanupOk,
            "Cleanup API /remove-automation-test-data/ returned success:false — stale data may interfere with the test");
        Log.info("Cleanup API success: " + cleanupOk);
    }

    // ── Main Test (priority 2) ────────────────────────────────────────────────

    @Test(priority = 2)
    public void ValidateaddNewTimesheetFunctionality() throws InterruptedException, IOException {
        WebDriverWait wait = new WebDriverWait(driverR, Duration.ofSeconds(15));

        // ── Step 1: Launch & Login ────────────────────────────────────────────
        launchLocalUrl();
        Log.info("Application launched: " + APP_URL_UI);
        Utility.showTooltip("Step 1 → Launching Application & Logging in as AutomationTestUser");

        lp.SendUserName();
        lp.SendPassword();
        lp.ClickonLoginBtn();
        Utility.waitForSeconds(2);

        // ASSERTION 1 — login success: URL must leave the login page
        assertLoginSuccess("AddNewTimesheet");

        // ASSERTION 2 — attendance landing page loaded: Clock In button is visible
        boolean attendancePageLoaded = false;
        try {
            wait.until(ExpectedConditions.elementToBeClickable(
                By.xpath("//button[normalize-space()='Clock In'] | //button[normalize-space()='Time In']")));
            attendancePageLoaded = true;
            Log.info("Attendance page loaded — Clock In button is clickable");
        } catch (Exception e) {
            Log.warn("Clock In button not found within 15s after login");
        }
        sf.assertTrue(attendancePageLoaded,
            "Attendance landing page did not load after login — Clock In / Time In button not found");

        Log.info("Logged in successfully");

        // ── Step 2: Navigate to Attendance ───────────────────────────────────
        Utility.showTooltip("Step 2 → Navigating to Attendance section");
        Log.info("Navigated to Attendance section");

        // ── Step 3: Clock In ─────────────────────────────────────────────────
        Utility.showTooltip("Step 3 → Clicking Time In (Clock In)");
        Log.info("Clicking Time In button");
        att.ClickonTimeIn();
        Utility.waitForSeconds(2);
        att.ClickonConfirmationBtn();
        Utility.waitForSeconds(3);

        String clockInMsg = getSuccessToast(wait, TOAST_CLOCK_IN, "Clock In");
        // ASSERTION 3 — exact Clock In message
        sf.assertEquals(clockInMsg, MSG_CLOCK_IN,
            "Clock In: toast message mismatch. Actual: [" + clockInMsg + "]");
        Log.info("Clock In validated — message: " + clockInMsg);
        Utility.showTooltip("Clock In recorded! Waiting " + INTERVAL_SECONDS + "s before Break In...");
        Utility.waitForSeconds(INTERVAL_SECONDS);

        // ASSERTION 4 — UI state: after Clock In the button text must change (Break In becomes clickable)
        boolean breakInBtnVisible = false;
        try {
            new WebDriverWait(driverR, Duration.ofSeconds(10)).until(
                ExpectedConditions.elementToBeClickable(
                    By.xpath("//*[contains(text(),'Start Break')]")));
            breakInBtnVisible = true;
        } catch (Exception ignored) {}
        sf.assertTrue(breakInBtnVisible,
            "After Clock In, the Break In button should be clickable — UI state transition failed");

        // ── Step 4: Break In ─────────────────────────────────────────────────
        Utility.showTooltip("Step 4 → Clicking Lunch/Break Time In");
        Log.info("Clicking Break In button");
        att.ClickonBreakIn();
        Utility.waitForSeconds(2);
        att.ClickonConfirmationBtn();
        Utility.waitForSeconds(2);

        String breakInMsg = getSuccessToast(wait, TOAST_BREAK_IN, "Break In");
        // ASSERTION 5 — exact Break In message
        sf.assertEquals(breakInMsg, MSG_BREAK_IN,
            "Break In: toast message mismatch. Actual: [" + breakInMsg + "]");
        Log.info("Break In validated — message: " + breakInMsg);
        Utility.showTooltip("Break In recorded!");

        // ── Step 5: Break Out ─────────────────────────────────────────────────
        Utility.showTooltip("Step 5 → Clicking Lunch/Break Time Out");
        Log.info("Clicking Break Out button");
        att.ClickonBreakOut();
        Utility.waitForSeconds(2);
        att.ClickonConfirmationBtn();
        Utility.waitForSeconds(2);

        String breakOutMsg = getSuccessToast(wait, TOAST_BREAK_OUT, "Break Out");
        // ASSERTION 6 — exact Break Out message
        sf.assertEquals(breakOutMsg, MSG_BREAK_OUT,
            "Break Out: toast message mismatch. Actual: [" + breakOutMsg + "]");
        Log.info("Break Out validated — message: " + breakOutMsg);
        Utility.showTooltip("Break Out recorded!");

        // ── Step 6: Clock Out ─────────────────────────────────────────────────
        Utility.showTooltip("Step 6 → Clicking Time Out (Clock Out)");
        Log.info("Clicking Clock Out button");
        att.ClickonTimeOut();
        Utility.waitForSeconds(2);
        att.ClickonConfirmationBtn();
        Utility.waitForSeconds(2);

        String clockOutMsg = getSuccessToast(wait, TOAST_CLOCK_OUT, "Clock Out");
        // ASSERTION 7 — exact Clock Out message
        sf.assertEquals(clockOutMsg, MSG_CLOCK_OUT,
            "Clock Out: toast message mismatch. Actual: [" + clockOutMsg + "]");
        Log.info("Clock Out validated — message: " + clockOutMsg);
        Utility.showTooltip("Full attendance cycle validated: Clock In → Break In → Break Out → Clock Out");

        // ASSERTION 8 — full cycle data integrity: all four messages are distinct (not empty/same)
        sf.assertFalse(clockInMsg.equals(breakInMsg),
            "Data integrity: Clock In and Break In messages should differ");
        sf.assertFalse(breakInMsg.equals(breakOutMsg),
            "Data integrity: Break In and Break Out messages should differ");
        sf.assertFalse(breakOutMsg.equals(clockOutMsg),
            "Data integrity: Break Out and Clock Out messages should differ");

        sf.assertAll();
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    /**
     * Waits for the success toast to become visible and returns its text.
     * On timeout, soft-fails and returns empty string so remaining steps still run.
     */
    private String getSuccessToast(WebDriverWait wait, String xpath, String action) {
        try {
            WebElement msg = wait.until(ExpectedConditions.visibilityOfElementLocated(By.xpath(xpath)));
            String text = msg.getText().trim();
            Utility.showCallout2(action + " — toast: " + text, msg);
            return text;
        } catch (Exception e) {
            Log.warn(action + " — success toast not visible: " + e.getMessage());
            sf.fail(action + " — success toast not visible after action");
            return "";
        }
    }

    /**
     * Asserts that the browser navigated away from the login page.
     * Fails softly so subsequent steps still run and all failures are reported together.
     */
    private void assertLoginSuccess(String context) {
        try {
            new WebDriverWait(driverR, Duration.ofSeconds(15))
                .until(driver -> !driver.getCurrentUrl().toLowerCase().contains(LOGIN_URL_FRAG));
            String url = driverR.getCurrentUrl();
            sf.assertFalse(url.toLowerCase().contains(LOGIN_URL_FRAG),
                "[" + context + "] Login failed — still on login page. URL: " + url);
            Log.info("[" + context + "] Login assertion passed — URL: " + url);
        } catch (Exception e) {
            sf.fail("[" + context + "] Login timed out — page did not navigate away from login within 15s");
            Log.error("[" + context + "] Login assertion timed out: " + e.getMessage());
        }
    }

    public void DeleteAutomationTestUserRecords(String token) {
        given()
            .contentType("application/json")
            .header("Authorization", "Token " + token)
            .when()
            .post(BASE_API + "/api/utils/remove-automation-test-data/")
            .then()
            .statusCode(200)
            .log().all();
    }

    // ── Teardown ──────────────────────────────────────────────────────────────

    @AfterClass
    public void closebrowser() {
        teardown();
    }
}
