package com.cms.testcases;

import com.cms.utility.Log;

import static io.restassured.RestAssured.given;

import java.io.IOException;
import java.text.ParseException;
import java.time.Duration;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;

import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.testng.Assert;
import org.testng.annotations.AfterClass;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Parameters;
import org.testng.annotations.Test;
import org.testng.asserts.SoftAssert;

import com.cms.basetest.BaseTest;
import com.cms.pageObjects.AddTaskPage;
import com.cms.utility.Utility;

import io.restassured.RestAssured;
import io.restassured.response.Response;

/**
 * TC_AddTask_01 : API-driven clock cycle + UI Add Task validation.
 *
 * Assertions:
 *   - getToken       : token is non-null and non-empty (hard Assert — hard gate)
 *   - DeleteTestUserRecord  : cleanup API returns success:true
 *   - ValidateClockIn       : HTTP 200, success:true, clock_in_datetime set, id > 0
 *   - ValidateBreakIn       : HTTP 200, success:true, break_in_datetime set
 *   - ValidateBreakOut      : HTTP 200, success:true, break_out_datetime set
 *   - ValidateClockOut      : HTTP 200, success:true, clock_out_datetime set
 *   - ValidateAddTask       : login URL assertion, task toast exact-match, sf.assertAll()
 */
public class AddTaskTest extends BaseTest {

    public SoftAssert sf;
    public JavascriptExecutor js;
    public String clockInDate;
    public String clockInTime;
    public String updatedTimeStr;

    private static final String BASE_API    = "https://timesheet.ndtatlas.com/";
    private static final String CLOCK_API   = BASE_API + "api/clock-entries/action-test/";
    private static final String CLEANUP_API = BASE_API + "api/utils/remove-automation-test-data/";
    private static final String LOGIN_URL_FRAG = "login";
    private static final String EXPECTED_TASK_MSG = "Task created successfully!";

    @BeforeClass
    @Parameters("browser")
    public void openUrl(String browser) throws IOException {
        initBrowser(browser);
        creatingObject();
        sf = new SoftAssert();
        Utility.showTooltip("Executing Automation Script to Validate Add Task Scenario");
    }

    // ── Priority 0: Token fetch — hard gate ──────────────────────────────────

    @Test(priority = 0)
    public static String getToken() {
        RestAssured.baseURI = "https://timesheet.ndtatlas.com/";
        Response response = given()
            .header("Content-Type", "application/json")
            .body("{ \"username\": \"AutomationTestUser\", \"password\": \"Test@123\" }")
            .when().post("/api/auth/login/")
            .then().statusCode(200)
            .extract().response();

        String token = response.jsonPath().getString("data.token");
        // Hard assertions — if the token is null the entire test class is meaningless
        Assert.assertNotNull(token,
            "Auth token is null — /api/auth/login/ may have failed or returned unexpected JSON");
        Assert.assertFalse(token.trim().isEmpty(),
            "Auth token is empty — server returned a blank token");

        Log.info("Token: " + token);
        return token;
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

        String token = loginResp.jsonPath().getString("data.token");
        sf.assertNotNull(token, "DeleteTestUserRecord: auth token must not be null");
        Log.info("Token fetched: " + token);

        Response cleanupResp = given()
            .contentType("application/json")
            .header("Authorization", "Token " + token)
            .when().post(CLEANUP_API)
            .then().statusCode(200)
            .log().all()
            .extract().response();

        // DATA INTEGRITY: cleanup must report success
        boolean cleanupOk = cleanupResp.jsonPath().getBoolean("success");
        sf.assertTrue(cleanupOk,
            "Cleanup API returned success:false — stale data may corrupt subsequent steps");
    }

    // ── Priority 2–5: API clock cycle ────────────────────────────────────────

    @Test(priority = 2)
    public void ValidateClockIn() throws InterruptedException, IOException {
        String token = getToken();
        clockInDate = AddTaskPage.generateRandomDate();
        clockInTime = "05:00:00";
        String timein = clockInDate + "T" + clockInTime + "Z";
        Log.info("CLOCK_IN target: " + timein);

        HashMap<String, String> data = new HashMap<>();
        data.put("action", "CLOCK_IN");
        data.put("action_date", clockInDate);
        data.put("action_time", clockInTime);

        Response resp = given()
            .contentType("application/json")
            .header("Authorization", "Token " + token)
            .body(data)
            .when().post(CLOCK_API)
            .then().statusCode(200)
            .log().all()
            .extract().response();

        // ASSERTION: API success flag
        Assert.assertTrue(resp.jsonPath().getBoolean("success"),
            "CLOCK_IN API: success flag is false — action rejected by server");

        // ASSERTION: record ID is a positive integer
        Integer recordId = resp.jsonPath().getInt("data.id");
        Assert.assertNotNull(recordId, "CLOCK_IN API: data.id is null");
        Assert.assertTrue(recordId > 0,
            "CLOCK_IN API: data.id must be > 0, got: " + recordId);

        // ASSERTION: clock_in_datetime is populated in the returned record
        String clockInDt = resp.jsonPath().getString("data.clock_in_datetime");
        Assert.assertNotNull(clockInDt,
            "CLOCK_IN API: data.clock_in_datetime is null — server did not record the action");
        Assert.assertFalse(clockInDt.trim().isEmpty(),
            "CLOCK_IN API: data.clock_in_datetime is empty");

        // ASSERTION: break_in/out and clock_out are still null (correct initial state)
        Assert.assertNull(resp.jsonPath().getString("data.break_in_datetime"),
            "CLOCK_IN API: break_in_datetime should be null immediately after Clock In");
        Assert.assertNull(resp.jsonPath().getString("data.clock_out_datetime"),
            "CLOCK_IN API: clock_out_datetime should be null immediately after Clock In");

        Log.info("Clock-In validated — record id: " + recordId + ", clock_in: " + clockInDt);
    }

    @Test(priority = 3, dependsOnMethods = "ValidateClockIn")
    public void ValidateBreakIn() throws InterruptedException, IOException {
        String token = getToken();
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("HH:mm:ss");
        LocalTime breakInTime = LocalTime.parse(clockInTime, fmt).plusHours(1);
        updatedTimeStr = breakInTime.format(fmt);
        Log.info("BREAK_IN target time: " + updatedTimeStr);

        HashMap<String, String> data = new HashMap<>();
        data.put("action", "BREAK_IN");
        data.put("action_date", clockInDate);
        data.put("action_time", updatedTimeStr);

        Response resp = given()
            .contentType("application/json")
            .header("Authorization", "Token " + token)
            .body(data)
            .when().post(CLOCK_API)
            .then().statusCode(200)
            .log().all()
            .extract().response();

        // ASSERTION: success flag
        Assert.assertTrue(resp.jsonPath().getBoolean("success"),
            "BREAK_IN API: success flag is false");

        // ASSERTION: break_in_datetime is now set
        String breakInDt = resp.jsonPath().getString("data.break_in_datetime");
        Assert.assertNotNull(breakInDt,
            "BREAK_IN API: data.break_in_datetime is null after BREAK_IN action");
        Assert.assertFalse(breakInDt.trim().isEmpty(),
            "BREAK_IN API: data.break_in_datetime is empty");

        // ASSERTION: clock_in_datetime is still present (not overwritten)
        String clockInDt = resp.jsonPath().getString("data.clock_in_datetime");
        Assert.assertNotNull(clockInDt,
            "BREAK_IN API: clock_in_datetime must remain set after BREAK_IN");

        // ASSERTION: break_out and clock_out still null
        Assert.assertNull(resp.jsonPath().getString("data.break_out_datetime"),
            "BREAK_IN API: break_out_datetime should still be null");
        Assert.assertNull(resp.jsonPath().getString("data.clock_out_datetime"),
            "BREAK_IN API: clock_out_datetime should still be null");

        Log.info("Break-In validated — break_in: " + breakInDt);
    }

    @Test(priority = 4, dependsOnMethods = "ValidateBreakIn")
    public void ValidateBreakOut() throws InterruptedException, IOException {
        String token = getToken();
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("HH:mm:ss");
        String breakOutTimeStr = LocalTime.parse(updatedTimeStr, fmt).plusHours(1).format(fmt);
        Log.info("BREAK_OUT target time: " + breakOutTimeStr);

        HashMap<String, String> data = new HashMap<>();
        data.put("action", "BREAK_OUT");
        data.put("action_date", clockInDate);
        data.put("action_time", breakOutTimeStr);

        Response resp = given()
            .contentType("application/json")
            .header("Authorization", "Token " + token)
            .body(data)
            .when().post(CLOCK_API)
            .then().statusCode(200)
            .log().all()
            .extract().response();

        // ASSERTION: success flag
        Assert.assertTrue(resp.jsonPath().getBoolean("success"),
            "BREAK_OUT API: success flag is false");

        // ASSERTION: break_out_datetime is now set
        String breakOutDt = resp.jsonPath().getString("data.break_out_datetime");
        Assert.assertNotNull(breakOutDt,
            "BREAK_OUT API: data.break_out_datetime is null after BREAK_OUT action");
        Assert.assertFalse(breakOutDt.trim().isEmpty(),
            "BREAK_OUT API: data.break_out_datetime is empty");

        // ASSERTION: clock_in and break_in are still present
        Assert.assertNotNull(resp.jsonPath().getString("data.clock_in_datetime"),
            "BREAK_OUT API: clock_in_datetime must remain set");
        Assert.assertNotNull(resp.jsonPath().getString("data.break_in_datetime"),
            "BREAK_OUT API: break_in_datetime must remain set after BREAK_OUT");

        // ASSERTION: clock_out still null
        Assert.assertNull(resp.jsonPath().getString("data.clock_out_datetime"),
            "BREAK_OUT API: clock_out_datetime should still be null");

        Log.info("Break-Out validated — break_out: " + breakOutDt);
    }

    @Test(priority = 5, dependsOnMethods = "ValidateBreakOut")
    public void ValidateClockOut() throws InterruptedException, IOException {
        String token = getToken();
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("HH:mm:ss");
        String clockOutTimeStr = LocalTime.parse(updatedTimeStr, fmt).plusHours(9).format(fmt);
        Log.info("CLOCK_OUT target time: " + clockOutTimeStr);

        HashMap<String, String> data = new HashMap<>();
        data.put("action", "CLOCK_OUT");
        data.put("action_date", clockInDate);
        data.put("action_time", clockOutTimeStr);

        Response resp = given()
            .contentType("application/json")
            .header("Authorization", "Token " + token)
            .body(data)
            .when().post(CLOCK_API)
            .then().statusCode(200)
            .log().all()
            .extract().response();

        // ASSERTION: success flag
        Assert.assertTrue(resp.jsonPath().getBoolean("success"),
            "CLOCK_OUT API: success flag is false");

        // ASSERTION: clock_out_datetime is now set — the full record is complete
        String clockOutDt = resp.jsonPath().getString("data.clock_out_datetime");
        Assert.assertNotNull(clockOutDt,
            "CLOCK_OUT API: data.clock_out_datetime is null after CLOCK_OUT action");
        Assert.assertFalse(clockOutDt.trim().isEmpty(),
            "CLOCK_OUT API: data.clock_out_datetime is empty");

        // ASSERTION: all four timestamps are populated — full cycle integrity check
        Assert.assertNotNull(resp.jsonPath().getString("data.clock_in_datetime"),
            "CLOCK_OUT API: clock_in_datetime must remain set");
        Assert.assertNotNull(resp.jsonPath().getString("data.break_in_datetime"),
            "CLOCK_OUT API: break_in_datetime must remain set");
        Assert.assertNotNull(resp.jsonPath().getString("data.break_out_datetime"),
            "CLOCK_OUT API: break_out_datetime must remain set");

        Log.info("Clock-Out validated — full attendance record complete. clock_out: " + clockOutDt);
    }

    // ── Priority 6: UI — Add Task ─────────────────────────────────────────────

    @Test(priority = 6)
    public void ValidateAddTaskFunctionalityAfterClockOut() throws InterruptedException, IOException, ParseException {
        sf = new SoftAssert();
        WebDriverWait wait = new WebDriverWait(driverR, Duration.ofSeconds(15));

        Utility.showTooltip("Step 1 → Launching Timesheet Application via Automation Script");
        launchUrl();
        Utility.waitForSeconds(2);

        lp.SendUserName();
        lp.SendPassword();
        lp.ClickonLoginBtn();
        Utility.waitForSeconds(2);

        // ASSERTION 1 — login: URL must leave the login page
        assertLoginSuccess("AddTask");

        // ASSERTION 2 — My Timesheet navigation visible after login
        boolean myTimesheetVisible = false;
        try {
            wait.until(ExpectedConditions.elementToBeClickable(
                By.xpath("//*[contains(normalize-space(),'My Timesheet') or contains(normalize-space(),'Timesheet')]")));
            myTimesheetVisible = true;
        } catch (Exception ignored) {}
        sf.assertTrue(myTimesheetVisible,
            "My Timesheet button/link not found after login — dashboard may not have loaded");

        att.ClickonMyTimesheet();
        att.ClickonResetBtn();
        Utility.waitForSeconds(2);

        // ASSERTION 3 — Add Task button present in timesheet view
        boolean addTaskVisible = false;
        try {
            wait.until(ExpectedConditions.elementToBeClickable(
                By.xpath("(//*[contains(text(),'Add Task')])[1]")));
            addTaskVisible = true;
        } catch (Exception ignored) {}
        sf.assertTrue(addTaskVisible,
            "Add Task button not found — timesheet view may not have loaded correctly");

        att.ClickonAddTask();
        att.SelectSubProcess();
        att.ClickonActivity();
        att.SendTaskDescription();
        att.SendTaskDuration();
        att.ClickonTaskSubmit();

        // ASSERTION 4 — exact task creation success message
        String actualMsg = att.GetTaskSuccessfulNotification();
        sf.assertNotNull(actualMsg,
            "Task success message is null — GetTaskSuccessfulNotification() returned null");
        sf.assertFalse(actualMsg.trim().isEmpty(),
            "Task success message is empty after submission");
        sf.assertEquals(actualMsg, EXPECTED_TASK_MSG,
            "Task creation message mismatch. Expected: [" + EXPECTED_TASK_MSG + "] Actual: [" + actualMsg + "]");
        Log.info("Task created successfully — message: " + actualMsg);
        Utility.showTooltip("Task created successfully! Message: " + actualMsg);

        Utility.waitForSeconds(2);
        sf.assertAll();
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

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
            .when().post(CLEANUP_API)
            .then().statusCode(200)
            .log().all();
    }

    @AfterClass
    public void closebrowser() {
        teardown();
    }
}
