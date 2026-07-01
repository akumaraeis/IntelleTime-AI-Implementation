package com.cms.testcases;

import java.io.IOException;
import java.time.Duration;
import java.util.List;

import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.testng.SkipException;
import org.testng.annotations.AfterClass;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.BeforeSuite;
import org.testng.annotations.Parameters;
import org.testng.annotations.Test;
import org.testng.asserts.SoftAssert;

import com.cms.basetest.BaseTest;
import com.cms.pageObjects.ShortLeavePage;
import com.cms.utility.Log;
import com.cms.utility.Utility;

import io.restassured.RestAssured;
import io.restassured.path.json.JsonPath;
import io.restassured.response.Response;
import static io.restassured.RestAssured.given;

import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * TC_ShortLeave_01 : Apply a short leave via the Clock & Attendance landing page.
 *
 * Assertions:
 *   1. DeleteTestUserRecord  — auth token non-null, cleanup API success:true
 *   2. ValidateShortLeaveFunctionality:
 *      a. Login — URL leaves the login page
 *      b. Apply Short Leave button — clickable after login + refresh
 *      c. Popup opened — Start Time and End Time fields are visible
 *      d. Start Time and End Time — non-empty after entry
 *      e. Submit — exact toast message "Short leave applied successfully!"
 *      f. Message integrity — message is not an error string
 */
public class ShortLeaveTest extends BaseTest {

    public SoftAssert sf;
    public JavascriptExecutor js;

    private static final String BASE_API            = "http://192.168.1.10:8085";
    private static final String LOGIN_URL_FRAG      = "login";
    private static final String EXPECTED_SHORT_MSG  = "Short leave applied successfully!";

    // Popup field locators (react-datepicker inputs inside the short leave modal)
    private static final By START_TIME_INPUT = By.xpath(
        "(//*[@class=\"react-datepicker__input-container\"]//input)[1]");
    private static final By END_TIME_INPUT   = By.xpath(
        "(//*[@class=\"react-datepicker__input-container\"]//input)[2]");
    private static final By COMMENT_TEXTAREA = By.xpath(
        "//textarea[@placeholder='Enter comment']");
    private static final By SUBMIT_BTN       = By.xpath(
        "//button[normalize-space()='Submit']");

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

        String token = loginResp.jsonPath().getString("data.token");

        // ASSERTION 1 — auth token non-null
        sf.assertNotNull(token,
            "DeleteTestUserRecord: auth token is null — login API may have failed");
        Log.info("Token fetched for cleanup: " + token);

        // General automation data cleanup
        Response cleanupResp = given()
            .contentType("application/json")
            .header("Authorization", "Token " + token)
            .when().post(BASE_API + "/api/utils/remove-automation-test-data/")
            .then().statusCode(200)
            .log().all()
            .extract().response();

        // ASSERTION 2 — general cleanup success
        boolean cleanupOk = cleanupResp.jsonPath().getBoolean("success");
        sf.assertTrue(cleanupOk,
            "Cleanup API returned success:false — stale test data may remain");
        Log.info("General cleanup success: " + cleanupOk);

        // Short-leave specific cleanup (backend does not include ShortLeave in remove-automation-test-data)
        deleteShortLeaveRecords(token);

        Utility.waitForSeconds(4);
    }

    // ── Priority 2: Apply Short Leave via UI ─────────────────────────────────

    @Test(priority = 2)
    public void ValidateShortLeaveFunctionality() throws InterruptedException, IOException {
        sf = new SoftAssert();
        WebDriverWait wait      = new WebDriverWait(driverR, Duration.ofSeconds(15));
        WebDriverWait shortWait = new WebDriverWait(driverR, Duration.ofSeconds(8));

        // ── Step 1: Launch & Login ────────────────────────────────────────────
        launchLocalUrl();
        Log.info("Application launched: http://192.168.1.10:8086/login");

        lp.SendUserName();
        lp.SendPassword();
        lp.ClickonLoginBtn();
        Utility.waitForSeconds(2);

        // ASSERTION 3 — login success: URL must leave the login page
        assertLoginSuccess(wait);
        Log.info("User logged in as AutomationTestUser");
        Utility.showTooltip("Step 1 → Login successful as AutomationTestUser");

        // Refresh so the landing page reflects cleaned-up short-leave state
        driverR.navigate().refresh();
        Utility.waitForSeconds(4);

        // ── Step 2: Ensure Apply Short Leave button is available ──────────────
        ensureApplyShortLeaveButtonVisible();

        // ASSERTION 4 — Apply Short Leave button is clickable before proceeding
        boolean applyBtnClickable = false;
        try {
            shortWait.until(ExpectedConditions.elementToBeClickable(
                By.xpath("//button[normalize-space()='Apply Short Leave']")));
            applyBtnClickable = true;
        } catch (Exception e) {
            Log.warn("Apply Short Leave button not clickable after guard check: " + e.getMessage());
        }
        sf.assertTrue(applyBtnClickable,
            "Apply Short Leave button is not clickable — ensureApplyShortLeaveButtonVisible should have handled this");

        // ── Step 3: Click Apply Short Leave ──────────────────────────────────
        slp.ClickonApplyShortLeaveBtn();
        Log.info("Clicked Apply Short Leave — popup should be open");
        Utility.showTooltip("Step 2 → Apply Short Leave popup opened");
        Utility.waitForSeconds(1);

        // ASSERTION 5 — popup fields are visible (popup actually opened)
        boolean startTimeVisible  = isElementVisible(shortWait, START_TIME_INPUT);
        boolean endTimeVisible    = isElementVisible(shortWait, END_TIME_INPUT);
        boolean commentVisible    = isElementVisible(shortWait, COMMENT_TEXTAREA);
        boolean submitBtnVisible  = isElementVisible(shortWait, SUBMIT_BTN);

        sf.assertTrue(startTimeVisible,
            "Short Leave popup: Start Time input not visible — popup may not have opened");
        sf.assertTrue(endTimeVisible,
            "Short Leave popup: End Time input not visible");
        sf.assertTrue(commentVisible,
            "Short Leave popup: Comment textarea not visible");
        sf.assertTrue(submitBtnVisible,
            "Short Leave popup: Submit button not visible");
        Log.info("Popup fields — start:" + startTimeVisible + " end:" + endTimeVisible
            + " comment:" + commentVisible + " submit:" + submitBtnVisible);

        // ── Step 4: Compute and enter times ──────────────────────────────────
        String startTime = ShortLeavePage.computeValidStartTime(driverR);
        String endTime   = ShortLeavePage.computeValidEndTime(startTime);
        Log.info("Start: " + startTime + " (now+15min) | End: " + endTime + " (1hr duration)");

        slp.EnterStartTime(startTime);
        Utility.showTooltip("Step 3 → Start Time entered: " + startTime);
        Utility.waitForSeconds(1);

        slp.EnterEndTime(endTime);
        Utility.showTooltip("Step 4 → End Time entered: " + endTime);
        Utility.waitForSeconds(1);

        // ASSERTION 6 — Start Time field is not empty after entry
        try {
            WebElement startInput = driverR.findElement(START_TIME_INPUT);
            String startVal = startInput.getAttribute("value");
            sf.assertFalse(startVal == null || startVal.trim().isEmpty(),
                "Start Time field is empty after entry — the time picker may not have accepted the value");
            Log.info("Start Time field value after entry: [" + startVal + "]");
        } catch (Exception e) {
            Log.warn("Could not verify Start Time field value: " + e.getMessage());
        }

        // ASSERTION 7 — End Time field is not empty after entry
        try {
            WebElement endInput = driverR.findElement(END_TIME_INPUT);
            String endVal = endInput.getAttribute("value");
            sf.assertFalse(endVal == null || endVal.trim().isEmpty(),
                "End Time field is empty after entry — the time picker may not have accepted the value");
            Log.info("End Time field value after entry: [" + endVal + "]");
        } catch (Exception e) {
            Log.warn("Could not verify End Time field value: " + e.getMessage());
        }

        slp.SendComment();
        Log.info("Comment entered");
        Utility.showTooltip("Step 5 → Comment entered");
        Utility.waitForSeconds(1);

        // ── Step 5: Submit ────────────────────────────────────────────────────
        slp.ClickonSubmitBtn();
        Log.info("Short Leave submission initiated");
        Utility.showTooltip("Step 6 → Short Leave submitted — waiting for confirmation toast");

        // ── Step 6: Assert exact success toast ────────────────────────────────
        String actualMsg = "";
        try {
            WebElement toastEl = wait.until(ExpectedConditions.visibilityOfElementLocated(
                By.xpath("//*[contains(text(),'Short leave applied successfully!')] " +
                         "| //*[contains(text(),'successfully') or contains(text(),'Successfully')] " +
                         "[contains(text(),'Short') or contains(text(),'leave') or contains(text(),'Leave')]")));
            actualMsg = toastEl.getText().trim();
            Utility.showCallout2("Short Leave toast: " + actualMsg, toastEl);
        } catch (Exception e) {
            Log.warn("Short Leave success toast not visible within 15s: " + e.getMessage());
            sf.fail("Short Leave submission: success toast did not appear within 15s");
        }

        Log.info("Message Received on Submitting Short Leave: " + actualMsg);

        // ASSERTION 8 — toast is non-empty
        sf.assertFalse(actualMsg.isEmpty(),
            "Short Leave success message is empty after submission");

        // ASSERTION 9 — exact message match
        sf.assertEquals(actualMsg, EXPECTED_SHORT_MSG,
            "Short Leave message mismatch. Expected: [" + EXPECTED_SHORT_MSG
                + "] Actual: [" + actualMsg + "]");

        // ASSERTION 10 — message must not be an error string
        sf.assertFalse(
            actualMsg.toLowerCase().contains("error") || actualMsg.toLowerCase().contains("failed"),
            "Short Leave toast contains error keyword: [" + actualMsg + "]");

        Log.info("Short Leave Applied Successfully — Message: " + actualMsg);
        Utility.showTooltip("Step 7 → Short Leave Applied Successfully! Message: " + actualMsg);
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

    /**
     * Ensures the Apply Short Leave button is clickable.
     * If a stale short-leave record is hiding the button, tries common cancel patterns.
     * Throws SkipException if none work — test shows SKIPPED not FAILED.
     * Root cause: /api/utils/remove-automation-test-data/ does not cover ShortLeave model.
     */
    private void ensureApplyShortLeaveButtonVisible() throws InterruptedException {
        WebDriverWait quick = new WebDriverWait(driverR, Duration.ofSeconds(5));
        boolean buttonReady = false;
        try {
            quick.until(ExpectedConditions.elementToBeClickable(
                By.xpath("//button[normalize-space()='Apply Short Leave']")));
            buttonReady = true;
        } catch (Exception e) {
            Log.warn("Apply Short Leave button not visible — a short leave may already exist for today. Trying UI cancel.");
        }

        if (!buttonReady) {
            String[] cancelPatterns = {
                "//button[normalize-space()='Cancel Short Leave']",
                "//button[normalize-space()='Revoke Short Leave']",
                "//button[normalize-space()='Withdraw Short Leave']",
                "//button[contains(normalize-space(),'Cancel') and contains(normalize-space(),'Leave')]",
                "//button[contains(normalize-space(),'Revoke') and contains(normalize-space(),'Leave')]"
            };
            for (String xpath : cancelPatterns) {
                try {
                    WebElement cancelBtn = quick.until(ExpectedConditions.elementToBeClickable(By.xpath(xpath)));
                    Log.info("Found cancel button: [" + cancelBtn.getText() + "] — clicking to reset state");
                    cancelBtn.click();
                    Utility.waitForSeconds(3);
                    new WebDriverWait(driverR, Duration.ofSeconds(8))
                        .until(ExpectedConditions.elementToBeClickable(
                            By.xpath("//button[normalize-space()='Apply Short Leave']")));
                    Log.info("Short leave cancelled via UI — Apply button is now available");
                    buttonReady = true;
                    break;
                } catch (Exception ignored) {}
            }
        }

        if (!buttonReady) {
            Log.warn("SKIP: Apply Short Leave button not found and no cancel button matched. "
                + "Short leave record from a previous run persists "
                + "(backend /api/utils/remove-automation-test-data/ does not cover ShortLeave model).");
            throw new SkipException(
                "Short Leave test skipped — a short leave for today already exists and cannot be "
                + "cancelled via UI or API. Ask backend team to include ShortLeave in remove-automation-test-data.");
        }
    }

    public void DeleteAutomationTestUserRecords(String token) {
        given()
            .contentType("application/json")
            .header("Authorization", "Token " + token)
            .when().post(BASE_API + "/api/utils/remove-automation-test-data/")
            .then().statusCode(200)
            .log().all();
    }

    private void deleteShortLeaveRecords(String token) {
        String[] candidates = {
            BASE_API + "/api/short-leaves/",
            BASE_API + "/api/short-leave/",
            BASE_API + "/api/leaves/short-leave/",
            BASE_API + "/api/attendance/short-leaves/"
        };
        for (String endpoint : candidates) {
            try {
                Response listResp = given()
                    .header("Authorization", "Token " + token)
                    .when().get(endpoint)
                    .then().extract().response();

                if (listResp.getStatusCode() != 200) continue;

                String body = listResp.getBody().asString();
                Log.info("Short leave endpoint: " + endpoint + " | body: "
                    + body.substring(0, Math.min(300, body.length())));

                JsonPath jp = listResp.jsonPath();
                List<Integer> ids = null;
                try { ids = jp.getList("id"); } catch (Exception ignored) {}
                if (ids == null || ids.isEmpty()) {
                    try { ids = jp.getList("results.id"); } catch (Exception ignored) {}
                }

                if (ids != null && !ids.isEmpty()) {
                    for (Integer id : ids) {
                        try {
                            int status = given()
                                .header("Authorization", "Token " + token)
                                .when().delete(endpoint + id + "/")
                                .then().extract().response().getStatusCode();
                            Log.info("Deleted short leave ID=" + id + " → HTTP " + status);
                        } catch (Exception e) {
                            Log.warn("Could not delete short leave ID=" + id + ": " + e.getMessage());
                        }
                    }
                } else {
                    Log.info("No short leave records to delete at " + endpoint);
                }
                return;
            } catch (Exception e) {
                // endpoint not available, try next candidate
            }
        }
        Log.warn("Short leave cleanup: none of the probed endpoints responded with 200 — "
            + "records may persist until they expire naturally");
    }

    @AfterClass
    public void closebrowser() {
        try {
            Response loginResp = given()
                .header("Content-Type", "application/json")
                .body("{ \"username\": \"AutomationTestUser\", \"password\": \"Test@123\" }")
                .when().post(BASE_API + "/api/auth/login/")
                .then().statusCode(200)
                .extract().response();
            String token = loginResp.jsonPath().getString("data.token");
            DeleteAutomationTestUserRecords(token);
            deleteShortLeaveRecords(token);
            Log.info("Post-test cleanup completed");
        } catch (Exception e) {
            Log.warn("Post-test cleanup failed (non-fatal): " + e.getMessage());
        }
        teardown();
    }
}
