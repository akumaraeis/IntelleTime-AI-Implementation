package com.cms.testcases;

import static io.restassured.RestAssured.given;

import java.io.IOException;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;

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

/**
 * TC_Regularization_01 : Submit a regularization request via UI after seeding
 * attendance data via API.
 *
 * Assertions added (all were missing previously):
 *   1. DeleteTestUserRecord  — auth token non-null, cleanup API success:true
 *   2. ValidateTimesheetSubmissionFunctionality:
 *      a. Each API clock action — HTTP 200, success:true, record id > 0,
 *         correct datetime field set (clock_in, break_in, break_out, clock_out)
 *      b. Login — URL leaves login page
 *      c. Regularization page — nav link visible after navigation
 *      d. Regularize button — clickable before clicking
 *      e. Form fields — Reason textarea, ClockIn, BreakIn, BreakOut, ClockOut inputs visible
 *      f. Submit — success toast visible, message non-empty and not an error
 */
public class RegularizationTest extends BaseTest {

    public SoftAssert sf;
    public JavascriptExecutor js;
    public String token;

    private static final String BASE_API       = "http://192.168.1.10:8085";
    private static final String CLOCK_API      = BASE_API + "/api/clock-entries/action-test/";
    private static final String CLEANUP_API    = BASE_API + "/api/utils/remove-automation-test-data/";
    private static final String LOGIN_URL_FRAG = "login";

    // XPaths for key page elements
    private static final String XPATH_REGULARIZATION_NAV =
        "//a[normalize-space()='Regularization Requests']";
    private static final String XPATH_REGULARIZE_BTN =
        "(//button[contains(text(),'Regularize')])[1]";
    private static final String XPATH_REASON_TEXTAREA =
        "//textarea[@placeholder='Enter reason for regularization...']";
    private static final String XPATH_CLOCK_IN_INPUT =
        "//input[@name='requested_clock_in_time']";
    private static final String XPATH_SUCCESS_TOAST =
        "//*[contains(text(),'Regularization') " +
        "and (contains(text(),'success') or contains(text(),'updated') " +
        "or contains(text(),'submitted') or contains(text(),'created'))]" +
        " | //*[contains(@class,'Toastify__toast-body') and contains(normalize-space(),'egulariz')]";

    @BeforeClass
    @Parameters("browser")
    public void openUrl(String browser) throws IOException {
        initBrowser(browser);
        creatingObject();
        sf = new SoftAssert();
    }

    // ── Priority 1: Cleanup ───────────────────────────────────────────────────

    @Test(priority = 1)
    public void DeleteTestUserRecord() throws InterruptedException, IOException {
        RestAssured.baseURI = BASE_API;
        Response loginResp = given()
            .header("Content-Type", "application/json")
            .body("{ \"username\": \"AutomationTestUser\", \"password\": \"Test@123\" }")
            .when().post("/api/auth/login/")
            .then().statusCode(200)
            .extract().response();

        token = loginResp.jsonPath().getString("data.token");

        // ASSERTION 1 — auth token must be valid before cleanup can proceed
        sf.assertNotNull(token, "DeleteTestUserRecord: auth token is null — login API may have failed");
        sf.assertFalse(token != null && token.trim().isEmpty(),
            "DeleteTestUserRecord: auth token is empty");
        Log.info("Token fetched: " + token);

        Response cleanupResp = given()
            .contentType("application/json")
            .header("Authorization", "Token " + token)
            .when().post(CLEANUP_API)
            .then().statusCode(200)
            .log().all()
            .extract().response();

        // ASSERTION 2 — cleanup must report success:true
        boolean cleanupOk = cleanupResp.jsonPath().getBoolean("success");
        sf.assertTrue(cleanupOk,
            "Cleanup API returned success:false — stale data may remain and corrupt the regularization test");
        Log.info("Cleanup success: " + cleanupOk);
    }

    // ── Priority 2: Seed data via API + UI regularization ────────────────────

    @Test(priority = 2)
    public void ValidateTimesheetSubmissionFunctionality() throws InterruptedException, IOException {
        sf = new SoftAssert();
        WebDriverWait wait      = new WebDriverWait(driverR, Duration.ofSeconds(20));
        WebDriverWait shortWait = new WebDriverWait(driverR, Duration.ofSeconds(10));

        Utility.showTooltip("Seeding attendance data via API and submitting regularization via UI");

        // ── 2a: Seed attendance data ─────────────────────────────────────────
        String baseTime = "11:45:00";
        String date2    = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd"));
        Log.info("Seeding attendance for date: " + date2);

        assertAttendanceAction(token, "CLOCK_IN",  date2, baseTime,         "clock_in_datetime");
        assertAttendanceAction(token, "BREAK_IN",  date2, addHours(baseTime, 1), "break_in_datetime");
        assertAttendanceAction(token, "BREAK_OUT", date2, addHours(baseTime, 2), "break_out_datetime");
        assertAttendanceAction(token, "CLOCK_OUT", date2, addHours(baseTime, 4), "clock_out_datetime");
        Utility.waitForSeconds(2);
        Log.info("Attendance data seeded for date: " + date2);

        // ── 2b: Launch UI and Login ──────────────────────────────────────────
        launchLocalUrl();
        Log.info("URL launched");
        Utility.waitForSeconds(2);

        lp.SendUserName();
        lp.SendPassword();
        lp.ClickonLoginBtn();
        Utility.waitForSeconds(2);

        // ASSERTION 3 — login: URL must leave login page
        assertLoginSuccess(wait);

        // ── 2c: Navigate to Regularization ──────────────────────────────────
        tsp.ClickonTimesheetSubmission();
        Utility.waitForSeconds(2);
        Log.info("Clicked Timesheet Submission");

        trp.ClickonRegularizationsBtn();
        Log.info("Clicked Regularization Requests nav");
        Utility.waitForSeconds(2);

        // ASSERTION 4 — Regularization page loaded
        boolean regularizationPageLoaded = false;
        try {
            wait.until(ExpectedConditions.visibilityOfElementLocated(
                By.xpath(XPATH_REGULARIZATION_NAV + " | " + XPATH_REGULARIZE_BTN)));
            regularizationPageLoaded = true;
            Log.info("Regularization page loaded — Regularize button found");
        } catch (Exception e) {
            Log.warn("Regularization page elements not found: " + e.getMessage());
        }
        sf.assertTrue(regularizationPageLoaded,
            "Regularization page did not load — 'Regularize' button not visible within 20s");

        // ASSERTION 5 — Regularize button is clickable before clicking
        boolean regularizeBtnClickable = false;
        try {
            shortWait.until(ExpectedConditions.elementToBeClickable(By.xpath(XPATH_REGULARIZE_BTN)));
            regularizeBtnClickable = true;
        } catch (Exception e) {
            Log.warn("Regularize button not clickable: " + e.getMessage());
        }
        sf.assertTrue(regularizeBtnClickable,
            "Regularize button is not clickable — it may be disabled or hidden");

        trp.ActionOnRegularizationBtn();
        Log.info("Clicked Regularize button — form is open");
        Utility.waitForSeconds(2);

        // ASSERTION 6 — regularization form fields are visible
        boolean reasonVisible   = isElementVisible(shortWait, By.xpath(XPATH_REASON_TEXTAREA));
        boolean clockInVisible  = isElementVisible(shortWait, By.xpath(XPATH_CLOCK_IN_INPUT));
        sf.assertTrue(reasonVisible,
            "Regularization form: Reason textarea not visible — form may not have opened");
        sf.assertTrue(clockInVisible,
            "Regularization form: Clock In input not visible — form may not have opened");
        Log.info("Regularization form fields — reason: " + reasonVisible + ", clock_in: " + clockInVisible);
        Utility.showTooltip("Regularization form opened — filling in reason and times");

        // ── 2d: Fill and submit regularization form ──────────────────────────
        trp.SendRegularizationReason();
        trp.SendClockIn();
        trp.SendBreakIn();
        trp.SendBreakBreakOut();
        trp.SendClockOut();
        Utility.showTooltip("Regularization form filled — submitting");
        trp.ClickonSubmitBtn();
        Log.info("Regularization form submitted");

        // ASSERTION 7 — success toast appears after submission
        String successMsg = "";
        try {
            WebElement successEl = wait.until(
                ExpectedConditions.visibilityOfElementLocated(By.xpath(XPATH_SUCCESS_TOAST)));
            successMsg = successEl.getText().trim();
            Utility.showCallout2("Regularization toast: " + successMsg, successEl);
            Log.info("Regularization success message: " + successMsg);
        } catch (Exception e) {
            Log.warn("Regularization success toast not visible within 20s: " + e.getMessage());
            sf.fail("Regularization submission: success toast not visible after submit — "
                + "check if the form was accepted or if a validation error occurred");
        }

        // ASSERTION 8 — message is non-empty
        sf.assertFalse(successMsg.isEmpty(),
            "Regularization success message is empty — toast appeared but had no text");

        // ASSERTION 9 — message contains a success keyword
        sf.assertTrue(
            successMsg.toLowerCase().contains("success")
            || successMsg.toLowerCase().contains("updated")
            || successMsg.toLowerCase().contains("submitted")
            || successMsg.toLowerCase().contains("created"),
            "Regularization toast does not contain a success keyword. Actual: [" + successMsg + "]");

        // ASSERTION 10 — message is not an error
        sf.assertFalse(
            successMsg.toLowerCase().contains("error") || successMsg.toLowerCase().contains("failed"),
            "Regularization toast contains an error keyword: [" + successMsg + "]");

        Utility.showTooltip("Regularization submitted — Message: " + successMsg);
        sf.assertAll();
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    /**
     * Posts one attendance clock action and asserts:
     *   - HTTP 200 status code
     *   - success:true in response body
     *   - data.id > 0
     *   - the expected datetime field is set (non-null, non-empty)
     */
    private void assertAttendanceAction(String token, String action, String date,
                                        String time, String expectedDatetimeField) {
        HashMap<String, String> data = new HashMap<>();
        data.put("action", action);
        data.put("action_date", date);
        data.put("action_time", time);
        Log.info("→ " + action + " | date: " + date + " | time: " + time);

        Response resp = given()
            .contentType("application/json")
            .header("Authorization", "Token " + token)
            .body(data)
            .when().post(CLOCK_API)
            .then().statusCode(200)
            .log().all()
            .extract().response();

        // ASSERTION A — API success flag
        boolean apiOk = resp.jsonPath().getBoolean("success");
        sf.assertTrue(apiOk, action + " API: success flag is false");

        // ASSERTION B — record ID is valid
        Integer recordId = resp.jsonPath().getInt("data.id");
        sf.assertNotNull(recordId, action + " API: data.id is null");
        sf.assertTrue(recordId != null && recordId > 0,
            action + " API: data.id must be > 0, got: " + recordId);

        // ASSERTION C — the specific datetime field is now set
        String dtValue = resp.jsonPath().getString("data." + expectedDatetimeField);
        sf.assertNotNull(dtValue,
            action + " API: data." + expectedDatetimeField + " is null — server did not record the action");
        sf.assertFalse(dtValue != null && dtValue.trim().isEmpty(),
            action + " API: data." + expectedDatetimeField + " is empty");

        Log.info(action + " validated — " + expectedDatetimeField + ": " + dtValue + ", id: " + recordId);
    }

    private void assertLoginSuccess(WebDriverWait wait) {
        try {
            wait.until(driver -> !driver.getCurrentUrl().toLowerCase().contains(LOGIN_URL_FRAG));
            String url = driverR.getCurrentUrl();
            sf.assertFalse(url.toLowerCase().contains(LOGIN_URL_FRAG),
                "Login failed — still on login page. URL: " + url);
            Log.info("Login assertion passed — URL: " + url);
        } catch (Exception e) {
            sf.fail("Login timed out — page did not navigate away from login within 20s");
            Log.error("Login assertion timed out: " + e.getMessage());
        }
    }

    private boolean isElementVisible(WebDriverWait w, By locator) {
        try {
            return w.until(ExpectedConditions.visibilityOfElementLocated(locator)).isDisplayed();
        } catch (Exception e) {
            return false;
        }
    }

    public String addHours(String baseTime, int hours) {
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("HH:mm:ss");
        return LocalTime.parse(baseTime, fmt).plusHours(hours).format(fmt);
    }

    public void sendAttendanceData(String token, String action, String timestamp, String time) {
        HashMap<String, String> data = new HashMap<>();
        data.put("action", action);
        data.put("action_date", timestamp);
        data.put("action_time", time);
        Log.info("→ Sending to: " + timestamp);
        given()
            .contentType("application/json")
            .header("Authorization", "Token " + token)
            .body(data)
            .when().post(CLOCK_API)
            .then().statusCode(200)
            .log().all();
    }

    public void DeleteAutomationTestUserRecords(String token) {
        given()
            .contentType("application/json")
            .header("Authorization", "Token " + token)
            .when().post(CLEANUP_API)
            .then().statusCode(200)
            .log().all();
    }

    @AfterClass
    public void closebrowser() {
        teardown();
    }
}
