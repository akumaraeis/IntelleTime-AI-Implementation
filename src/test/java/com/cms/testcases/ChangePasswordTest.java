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

/**
 * TC_ChangePassword_01 : Full password-change cycle via the Change Password module.
 *
 * Flow: Login → Change (Test@123 → Test@1234) → Assert redirect → Re-login with
 *       Test@1234 → Revert (Test@1234 → Test@123) → Assert redirect
 *
 * Assertions:
 *   1. Login success — URL leaves the login page; sidebar is rendered
 *   2. Change Password page loaded — all three input fields are displayed and enabled
 *   3. Password change submitted — app redirects (nav link disappears) OR toast appears
 *   4. Re-login with new password — URL leaves login page (confirms new password works)
 *   5. Revert form loaded — fields are visible again
 *   6. Revert submitted — app redirects again (confirms old password restored)
 *   7. Data integrity — both success flags are true before sf.assertAll()
 */
public class ChangePasswordTest extends BaseTest {

    public SoftAssert sf;
    public JavascriptExecutor js;

    private static final String LOGIN_URL_FRAG      = "login";
    private static final String CHANGE_PASSWORD_NAV =
        "//a[normalize-space()='Change Password']";
    private static final String TOAST_XPATH =
        "//*[contains(@class,'Toastify__toast-body') " +
        "or (@role='alert' and normalize-space(.)!='')]";

    // Change Password form field locators
    private static final By CURRENT_PW_INPUT = By.xpath("//input[@placeholder='Enter current password']");
    private static final By NEW_PW_INPUT      = By.xpath("//input[@placeholder='Enter new password']");
    private static final By CONFIRM_PW_INPUT  = By.xpath("//input[@placeholder='Confirm new password']");
    private static final By SUBMIT_BTN        = By.xpath("//span[normalize-space()='Submit']");

    @BeforeClass
    @Parameters("browser")
    public void openUrl(String browser) throws IOException {
        initBrowser(browser);
        creatingObject();
        sf = new SoftAssert();
    }

    @Test(priority = 1)
    public void ValidateChangePasswordFunctionality() throws InterruptedException, IOException {
        sf = new SoftAssert();
        WebDriverWait wait      = new WebDriverWait(driverR, Duration.ofSeconds(20));
        WebDriverWait shortWait = new WebDriverWait(driverR, Duration.ofSeconds(8));
        WebDriverWait toastWait = new WebDriverWait(driverR, Duration.ofSeconds(5));

        // ── Step 1: Launch & Login ────────────────────────────────────────────
        Utility.showTooltip("Step 1 → Launching Application & Logging in as AutomationTestUser");
        launchLocalUrl();
        Utility.waitForSeconds(3);
        lp.SendUserName();
        Utility.waitForSeconds(2);
        lp.SendPassword();
        Utility.waitForSeconds(2);
        lp.ClickonLoginBtn();
        Utility.waitForSeconds(3);

        // ASSERTION 1 — login: URL must leave the login page
        assertLoginSuccess("initial login", wait);

        // ASSERTION 2 — Change Password nav link is visible (sidebar rendered = dashboard loaded)
        boolean sidebarLoaded = false;
        try {
            shortWait.until(ExpectedConditions.visibilityOfElementLocated(
                By.xpath(CHANGE_PASSWORD_NAV)));
            sidebarLoaded = true;
            Log.info("Dashboard sidebar loaded — Change Password nav link is visible");
        } catch (Exception e) {
            Log.warn("Change Password nav link not visible after login: " + e.getMessage());
        }
        sf.assertTrue(sidebarLoaded,
            "Dashboard did not load after login — Change Password nav link is not visible within 8s");
        Log.info("Logged in successfully as AutomationTestUser");

        // ── Step 2: Navigate to Change Password ──────────────────────────────
        Utility.showTooltip("Step 2 → Navigating to Change Password module");
        tcp.ClickonChangePassword();
        Utility.waitForSeconds(3);

        // ASSERTION 3 — Change Password form fields are visible and enabled
        boolean currentPwReady = isElementDisplayedAndEnabled(shortWait, CURRENT_PW_INPUT);
        boolean newPwReady     = isElementDisplayedAndEnabled(shortWait, NEW_PW_INPUT);
        boolean confirmPwReady = isElementDisplayedAndEnabled(shortWait, CONFIRM_PW_INPUT);
        boolean submitReady    = isElementDisplayedAndEnabled(shortWait, SUBMIT_BTN);

        sf.assertTrue(currentPwReady,
            "Change Password form: Current Password input is not displayed/enabled");
        sf.assertTrue(newPwReady,
            "Change Password form: New Password input is not displayed/enabled");
        sf.assertTrue(confirmPwReady,
            "Change Password form: Confirm Password input is not displayed/enabled");
        sf.assertTrue(submitReady,
            "Change Password form: Submit button is not displayed/enabled");
        Log.info("Change Password page loaded — form fields: current=" + currentPwReady
            + " new=" + newPwReady + " confirm=" + confirmPwReady + " submit=" + submitReady);

        // ── Step 3: Fill form — Test@123 → Test@1234 ─────────────────────────
        Utility.showTooltip("Step 3 → Entering passwords (Test@123 → Test@1234)");
        tcp.ClickonCurrentPassword();
        Utility.waitForSeconds(2);
        tcp.ClickonNewPassword();
        Utility.waitForSeconds(2);
        tcp.ClickonconfirmPassword();
        Utility.waitForSeconds(2);

        // ASSERTION 4 — Current Password field has a value (not empty) after entry
        try {
            WebElement currentPwEl = driverR.findElement(CURRENT_PW_INPUT);
            String currentPwValue = currentPwEl.getAttribute("value");
            sf.assertFalse(currentPwValue == null || currentPwValue.trim().isEmpty(),
                "Current Password field is empty after entry — input may not have been accepted");
        } catch (Exception e) {
            Log.warn("Could not verify Current Password field value: " + e.getMessage());
        }

        // ── Step 4: Submit change ─────────────────────────────────────────────
        Utility.showTooltip("Step 4 → Submitting Change Password form");
        tcp.ClickonSubmitChangePasswordBtn();

        // ASSERTION 5 — password change succeeded (redirect or toast)
        boolean changeOk = assertPasswordChangeSuccess(wait, toastWait, "Change password");
        sf.assertTrue(changeOk,
            "Change password (Test@123 → Test@1234) — success not confirmed via redirect or toast");

        // ── Step 5: Re-login with new password ───────────────────────────────
        Utility.showTooltip("Step 5 → Re-logging in with new password Test@1234");
        launchLocalUrl();
        Utility.waitForSeconds(2);
        lp.SendUserName();
        Utility.waitForSeconds(1);
        driverR.findElement(By.xpath("//input[@placeholder='Enter password']"))
               .sendKeys("Test@1234");
        Utility.waitForSeconds(1);
        lp.ClickonLoginBtn();
        Utility.waitForSeconds(3);

        // ASSERTION 6 — re-login with new password succeeded (URL left login page)
        // This proves the password was actually changed in the database — not just a UI flash
        assertLoginSuccess("re-login with Test@1234", wait);
        Log.info("Re-logged in with new password Test@1234 — password change confirmed in backend");

        // ASSERTION 7 — sidebar rendered again with new password session
        boolean sidebarAfterRelogin = false;
        try {
            shortWait.until(ExpectedConditions.visibilityOfElementLocated(
                By.xpath(CHANGE_PASSWORD_NAV)));
            sidebarAfterRelogin = true;
        } catch (Exception e) {
            Log.warn("Sidebar not visible after re-login with new password: " + e.getMessage());
        }
        sf.assertTrue(sidebarAfterRelogin,
            "Dashboard did not load after re-login with Test@1234 — password change may have only partially worked");

        // ── Step 6: Revert — Test@1234 → Test@123 ────────────────────────────
        Utility.showTooltip("Step 6 → Reverting password back to Test@123");
        tcp.ClickonChangePassword();
        Utility.waitForSeconds(3);

        // ASSERTION 8 — revert form fields are visible
        boolean revertCurrentPwReady = isElementDisplayedAndEnabled(shortWait, CURRENT_PW_INPUT);
        boolean revertNewPwReady     = isElementDisplayedAndEnabled(shortWait, NEW_PW_INPUT);
        sf.assertTrue(revertCurrentPwReady,
            "Revert form: Current Password input is not visible — Change Password page may not have loaded");
        sf.assertTrue(revertNewPwReady,
            "Revert form: New Password input is not visible");
        Log.info("Change Password page loaded (revert) — fields ready");

        tcp.ClickonCurrentPassword2();
        Utility.waitForSeconds(2);
        tcp.ClickonNewPassword2();
        Utility.waitForSeconds(2);
        tcp.ClickonconfirmPassword2();
        Utility.waitForSeconds(2);

        Utility.showTooltip("Step 7 → Submitting revert form");
        tcp.ClickonSubmitChangePasswordBtn();

        // ASSERTION 9 — revert succeeded (redirect or toast)
        boolean revertOk = assertPasswordChangeSuccess(wait, toastWait, "Revert password");
        sf.assertTrue(revertOk,
            "Revert password (Test@1234 → Test@123) — success not confirmed via redirect or toast");

        // ASSERTION 10 — data integrity: both operations must have succeeded
        sf.assertTrue(changeOk && revertOk,
            "Full password cycle failed — change: " + changeOk + ", revert: " + revertOk
            + ". Password may not be restored to Test@123");

        Log.info("Change Password full cycle validated — password restored to Test@123");
        Utility.showTooltip("Step 8 → Password cycle complete — restored to Test@123");
        sf.assertAll();
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    /**
     * Asserts the browser navigated away from the login page within the timeout.
     * Soft-fails so subsequent steps still run.
     */
    private void assertLoginSuccess(String context, WebDriverWait wait) {
        try {
            wait.until(driver -> !driver.getCurrentUrl().toLowerCase().contains(LOGIN_URL_FRAG));
            String url = driverR.getCurrentUrl();
            sf.assertFalse(url.toLowerCase().contains(LOGIN_URL_FRAG),
                "[" + context + "] Login failed — still on login page. URL: " + url);
            Log.info("[" + context + "] Login assertion passed — URL: " + url);
        } catch (Exception e) {
            sf.fail("[" + context + "] Login timed out — page did not navigate away from login page");
            Log.error("[" + context + "] Login assertion timed out: " + e.getMessage());
        }
    }

    /**
     * Detects whether a password change submitted successfully.
     * Primary: app redirects (Change Password nav link disappears within 20s).
     * Fallback: a toast/alert element is visible on the same page.
     */
    private boolean assertPasswordChangeSuccess(WebDriverWait wait, WebDriverWait toastWait, String label) {
        try {
            wait.until(ExpectedConditions.invisibilityOfElementLocated(By.xpath(CHANGE_PASSWORD_NAV)));
            Log.info(label + " — success confirmed via redirect (app navigated away from dashboard)");
            return true;
        } catch (Exception eRedirect) {
            Log.info(label + " — no redirect detected; checking for toast");
        }
        try {
            WebElement toast = toastWait.until(
                ExpectedConditions.visibilityOfElementLocated(By.xpath(TOAST_XPATH)));
            String msg = toast.getText().trim();
            Log.info(label + " — toast found: [" + msg + "]");
            boolean hasSuccess = msg.toLowerCase().contains("success")
                || msg.toLowerCase().contains("changed")
                || msg.toLowerCase().contains("updated");
            sf.assertTrue(hasSuccess,
                label + " — toast appeared but did not contain success keyword: [" + msg + "]");
            return !msg.isEmpty();
        } catch (Exception eToast) {
            Log.warn(label + " — neither redirect nor toast detected after submit");
            return false;
        }
    }

    /** Returns true only if the element is both displayed AND enabled within the timeout. */
    private boolean isElementDisplayedAndEnabled(WebDriverWait w, By locator) {
        try {
            WebElement el = w.until(ExpectedConditions.visibilityOfElementLocated(locator));
            return el.isDisplayed() && el.isEnabled();
        } catch (Exception e) {
            return false;
        }
    }

    @AfterClass
    public void closebrowser() {
        teardown();
    }
}
