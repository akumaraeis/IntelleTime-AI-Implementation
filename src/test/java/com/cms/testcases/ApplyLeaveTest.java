package com.cms.testcases;

import static io.restassured.RestAssured.given;

import java.io.IOException;
import java.time.Duration;

import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.testng.annotations.AfterClass;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.BeforeSuite;
import org.testng.annotations.Parameters;
import org.testng.annotations.Test;
import org.testng.asserts.SoftAssert;

import com.cms.basetest.BaseTest;
import com.cms.utility.Log;
import com.cms.utility.Utility;

import io.restassured.RestAssured;
import io.restassured.response.Response;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * TC_ApplyLeave_01 : Apply a Full Day Casual Leave via the My Leaves module.
 *
 * Assertions:
 *   1. DeleteTestUserRecord — auth token non-null, cleanup API success:true
 *   2. ValidateapplyLeaveFunctionality:
 *      a. Login — URL leaves the login page
 *      b. My Leaves navigation — "+ Apply Leave" button is clickable after nav
 *      c. Leave form — From Date, To Date, Leave Type, Comment fields are present
 *      d. Submit — exact toast message "Leave applied successfully!"
 *      e. Message integrity — message is not an error string
 */
public class ApplyLeaveTest extends BaseTest {

    public SoftAssert sf;
    public JavascriptExecutor js;
    public String token;

    private static final String BASE_API           = "http://192.168.1.10:8085";
    private static final String CLEANUP_API        = BASE_API + "/api/utils/remove-automation-test-data/";
    private static final String LOGIN_URL_FRAG     = "login";
    private static final String EXPECTED_LEAVE_MSG = "Leave applied successfully!";

    // Form element locators used for presence assertions
    private static final By MY_LEAVES_NAV   = By.xpath("//*[contains(text(),'My Leaves')]");
    private static final By FROM_DATE_INPUT = By.xpath(
        "(//*[contains(@class,'form-control form-control-sm border')])[1]");
    private static final By TO_DATE_INPUT   = By.xpath(
        "(//*[contains(@class,'form-control form-control-sm border')])[2]");
    private static final By LEAVE_TYPE_DDL  = By.xpath("//select[@aria-label='Select Leave Type']");
    private static final By COMMENT_INPUT   = By.xpath("//textarea[@placeholder='Enter comment']");

    @BeforeSuite
    public void setupLogging() {
        Logger.getLogger("org.openqa.selenium.remote.http.WebSocket")
              .setLevel(Level.SEVERE);
    }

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

        // ASSERTION 1 — auth token non-null
        sf.assertNotNull(token,
            "DeleteTestUserRecord: auth token is null — login API may have failed");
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
            "Cleanup API returned success:false — prior leave data may block the test");
        Log.info("Cleanup success: " + cleanupOk);
    }

    // ── Priority 2: Apply Leave via UI ───────────────────────────────────────

    @Test(priority = 2)
    public void ValidateapplyLeaveFunctionality() throws InterruptedException, IOException {
        sf = new SoftAssert();
        WebDriverWait wait      = new WebDriverWait(driverR, Duration.ofSeconds(15));
        WebDriverWait shortWait = new WebDriverWait(driverR, Duration.ofSeconds(8));

        // ── Step 1: Launch & Login ────────────────────────────────────────────
        launchLocalUrl();
        lp.SendUserName();
        lp.SendPassword();
        lp.ClickonLoginBtn();
        Utility.waitForSeconds(2);

        // ASSERTION 3 — login success: URL must leave login page
        assertLoginSuccess(wait);
        Utility.showTooltip("Step 1 → Login successful as AutomationTestUser");

        // ── Step 2: Navigate to My Leaves ────────────────────────────────────

        // ASSERTION 4 — My Leaves nav link is visible (sidebar loaded)
        boolean myLeavesNavVisible = false;
        try {
            wait.until(ExpectedConditions.elementToBeClickable(MY_LEAVES_NAV));
            myLeavesNavVisible = true;
            Log.info("My Leaves sidebar nav is clickable");
        } catch (Exception e) {
            Log.warn("My Leaves nav not visible: " + e.getMessage());
        }
        sf.assertTrue(myLeavesNavVisible,
            "My Leaves navigation item is not visible — sidebar may not have rendered");

        // ── Step 3: Open Apply Leave form (navigate + click "+ Apply Leave" only) ─
        alp.OpenApplyLeaveForm();
        Utility.waitForSeconds(2);

        // ASSERTION 5 — leave form fields are rendered (form opened successfully)
        boolean fromDateVisible  = isElementVisible(shortWait, FROM_DATE_INPUT);
        boolean toDateVisible    = isElementVisible(shortWait, TO_DATE_INPUT);
        boolean leaveTypeVisible = isElementVisible(shortWait, LEAVE_TYPE_DDL);
        boolean commentVisible   = isElementVisible(shortWait, COMMENT_INPUT);

        sf.assertTrue(fromDateVisible,
            "Apply Leave form: From Date input not visible — form may not have opened");
        sf.assertTrue(toDateVisible,
            "Apply Leave form: To Date input not visible — form may not have opened");
        sf.assertTrue(leaveTypeVisible,
            "Apply Leave form: Leave Type dropdown not visible");
        sf.assertTrue(commentVisible,
            "Apply Leave form: Comment textarea not visible");
        Log.info("Leave form fields — fromDate:" + fromDateVisible + " toDate:" + toDateVisible
            + " leaveType:" + leaveTypeVisible + " comment:" + commentVisible);
        Utility.showTooltip("Step 2 → Apply Leave form opened and fields verified");

        // ── Step 4: Fill and submit the form, then assert success toast ─────────
        alp.FillAndSubmitApplyLeave();
        WebElement toastEl = null;
        String actualMsg   = "";
        try {
            toastEl = wait.until(ExpectedConditions.visibilityOfElementLocated(
                By.xpath("//div[contains(text(),'Leave applied successfully!')] " +
                         "| //*[contains(@class,'Toastify__toast-body') and contains(normalize-space(),'Leave')]")));
            actualMsg = toastEl.getText().trim();
            Utility.showCallout2("Leave toast: " + actualMsg, toastEl);
        } catch (Exception e) {
            Log.warn("Leave success toast not visible within 15s: " + e.getMessage());
            sf.fail("Apply Leave: success toast did not appear within 15s — submission may have failed");
        }

        Log.info("Message Received on Submitting Apply Leave: " + actualMsg);

        // ASSERTION 6 — toast is non-empty
        sf.assertFalse(actualMsg.isEmpty(),
            "Apply Leave success message is empty — toast appeared but had no text");

        // ASSERTION 7 — exact message match
        sf.assertEquals(actualMsg, EXPECTED_LEAVE_MSG,
            "Apply Leave message mismatch. Expected: [" + EXPECTED_LEAVE_MSG
                + "] Actual: [" + actualMsg + "]");

        // ASSERTION 8 — message must not be an error string
        sf.assertFalse(
            actualMsg.toLowerCase().contains("error") || actualMsg.toLowerCase().contains("failed"),
            "Apply Leave toast contains error keyword: [" + actualMsg + "]");

        Log.info("Leave Applied Successfully — Message: " + actualMsg);
        Utility.showTooltip("Step 3 → Leave Applied! Message: " + actualMsg);
        sf.assertAll();
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private void assertLoginSuccess(WebDriverWait wait) {
        try {
            wait.until(driver -> !driver.getCurrentUrl().toLowerCase().contains(LOGIN_URL_FRAG));
            String url = driverR.getCurrentUrl();
            sf.assertFalse(url.toLowerCase().contains(LOGIN_URL_FRAG),
                "Login failed — still on login page. URL: " + url);
            Log.info("Login assertion passed — URL: " + url);
        } catch (Exception e) {
            sf.fail("Login timed out — page did not navigate away from login within 15s");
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
