package com.cms.testcases;

import java.io.IOException;
import java.time.Duration;

import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.Select;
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

import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * TC_MyTicket_01 : Create a new support ticket through the My Ticket module.
 *
 * Assertions:
 *   1. Login success — URL leaves the login page
 *   2. My Ticket page loaded — "New Ticket" button is visible
 *   3. Form fields — Category, SubCategory, Priority dropdowns are displayed and enabled
 *   4. Category selection integrity — selected option is not the default placeholder
 *   5. Subject field — value is non-empty after entry
 *   6. Submit success — exact toast message "Ticket created successfully."
 *   7. Message content integrity — message is not a generic error string
 */
public class MyTicketTest extends BaseTest {

    public SoftAssert sf;
    public JavascriptExecutor js;

    private static final String EXPECTED_TICKET_MSG = "Ticket created successfully.";
    private static final String LOGIN_URL_FRAG      = "login";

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

    @Test(priority = 1)
    public void ValidateMyTicketCreationFunctionality() throws InterruptedException, IOException {
        WebDriverWait wait      = new WebDriverWait(driverR, Duration.ofSeconds(15));
        WebDriverWait shortWait = new WebDriverWait(driverR, Duration.ofSeconds(8));

        // ── Step 1: Launch & Login ────────────────────────────────────────────
        launchLocalUrl();
        Log.info("Application launched: http://192.168.1.10:8086/login");

        lp.SendUserName();
        lp.SendPassword();
        lp.ClickonLoginBtn();
        Utility.waitForSeconds(2);

        // ASSERTION 1 — login success: browser must leave the login page
        assertLoginSuccess(wait);

        Utility.showTooltip("Step 1 → Login successful as AutomationTestUser");

        // ── Step 2: Navigate to My Ticket ────────────────────────────────────
        mtp.ClickonMyTicket();
        Log.info("Navigated to My Ticket module");
        Utility.waitForSeconds(1);

        // ASSERTION 2 — My Ticket page loaded: New Ticket button must be visible
        boolean newTicketBtnVisible = false;
        try {
            wait.until(ExpectedConditions.elementToBeClickable(
                By.xpath("//button[normalize-space()='+ New Ticket'] | //a[contains(normalize-space(),'New Ticket')]")));
            newTicketBtnVisible = true;
            Log.info("My Ticket page loaded — '+ New Ticket' button is visible");
        } catch (Exception e) {
            Log.warn("'+ New Ticket' button not found after navigation: " + e.getMessage());
        }
        sf.assertTrue(newTicketBtnVisible,
            "My Ticket page did not load correctly — '+ New Ticket' button not found within 15s");
        Utility.showTooltip("Step 2 → Navigated to My Ticket Module");

        // ── Step 3: Open New Ticket Form ─────────────────────────────────────
        mtp.ClickonNewTicketBtn();
        Log.info("Clicked New Ticket button — form is open");
        Utility.waitForSeconds(1);

        // ASSERTION 3 — form fields are rendered and interactable
        // Note: SubCategory is a cascading field, disabled until a Category is chosen — verified separately below.
        boolean categoryFieldReady    = isElementDisplayedAndEnabled(shortWait, By.id("create-category"));
        boolean priorityFieldReady    = isElementDisplayedAndEnabled(shortWait, By.id("create-priority"));
        boolean subjectFieldReady     = isElementDisplayedAndEnabled(shortWait, By.id("create-subject"));
        boolean descFieldReady        = isElementDisplayedAndEnabled(shortWait, By.id("create-description"));

        sf.assertTrue(categoryFieldReady,    "New Ticket form: Category dropdown is not displayed or enabled");
        sf.assertTrue(priorityFieldReady,    "New Ticket form: Priority dropdown is not displayed or enabled");
        sf.assertTrue(subjectFieldReady,     "New Ticket form: Subject input is not displayed or enabled");
        sf.assertTrue(descFieldReady,        "New Ticket form: Description textarea is not displayed or enabled");
        Log.info("Form field presence: Category=" + categoryFieldReady
            + " Priority=" + priorityFieldReady + " Subject=" + subjectFieldReady + " Desc=" + descFieldReady);
        Utility.showTooltip("Step 3 → New Ticket form opened and all fields verified");

        // ── Step 4: Fill all input fields ────────────────────────────────────
        mtp.SelectCategory();
        Log.info("Category selected");

        // ASSERTION 4 — selected category is not the first placeholder ("--" or empty)
        try {
            WebElement categoryEl = driverR.findElement(By.id("create-category"));
            Select categorySelect = new Select(categoryEl);
            String selectedCategory = categorySelect.getFirstSelectedOption().getText().trim();
            sf.assertFalse(selectedCategory.isEmpty() || selectedCategory.startsWith("--") || selectedCategory.startsWith("Select"),
                "Category: placeholder is still selected after SelectCategory() — no option was actually chosen. Got: ["
                    + selectedCategory + "]");
            Log.info("Category selected value: [" + selectedCategory + "]");
        } catch (Exception e) {
            Log.warn("Could not verify selected category value: " + e.getMessage());
        }

        // ASSERTION 4b — SubCategory dropdown becomes enabled only after Category is selected (AJAX-populated)
        boolean subCategoryFieldReady;
        try {
            wait.until(ExpectedConditions.elementToBeClickable(By.id("create-subcategory")));
            subCategoryFieldReady = true;
        } catch (Exception e) {
            subCategoryFieldReady = false;
            Log.warn("SubCategory dropdown did not become enabled after Category selection: " + e.getMessage());
        }
        sf.assertTrue(subCategoryFieldReady, "New Ticket form: SubCategory dropdown is not displayed or enabled");

        mtp.SelectSubCategory();
        Log.info("SubCategory selected");

        mtp.SelectPriority();
        Log.info("Priority selected");

        // ASSERTION 5 — selected priority is valid (non-placeholder)
        try {
            WebElement priorityEl = driverR.findElement(By.id("create-priority"));
            Select prioritySelect = new Select(priorityEl);
            String selectedPriority = prioritySelect.getFirstSelectedOption().getText().trim();
            sf.assertFalse(selectedPriority.isEmpty() || selectedPriority.startsWith("--") || selectedPriority.startsWith("Select"),
                "Priority: placeholder is still selected. Got: [" + selectedPriority + "]");
            Log.info("Priority selected value: [" + selectedPriority + "]");
        } catch (Exception e) {
            Log.warn("Could not verify selected priority value: " + e.getMessage());
        }

        mtp.EnterSubject();
        Log.info("Subject entered");

        // ASSERTION 6 — subject field is not empty after entry
        try {
            WebElement subjectEl = driverR.findElement(By.id("create-subject"));
            String subjectValue = subjectEl.getAttribute("value");
            sf.assertFalse(subjectValue == null || subjectValue.trim().isEmpty(),
                "Subject field is empty after EnterSubject() — input may not have been accepted");
            Log.info("Subject field value: [" + subjectValue + "]");
        } catch (Exception e) {
            Log.warn("Could not verify subject field value: " + e.getMessage());
        }

        mtp.EnterDescription();
        Log.info("Description entered");

        Utility.showTooltip("Step 4 → All form fields filled and verified");

        // ── Step 5: Submit ───────────────────────────────────────────────────
        mtp.ClickonSubmitBtn();
        Log.info("Ticket submission initiated");
        Utility.showTooltip("Step 5 → Ticket submitted — waiting for confirmation toast");

        // ── Step 6: Assert exact success toast ────────────────────────────────
        // Use WebDriverWait BEFORE accessing the element to avoid NoSuchElementException race condition
        String actualMsg = "";
        try {
            WebElement toastEl = wait.until(ExpectedConditions.visibilityOfElementLocated(
                By.xpath("//div[contains(text(),'Ticket created successfully.')] " +
                         "| //*[contains(@class,'Toastify__toast-body') and contains(normalize-space(),'Ticket')]")));
            actualMsg = toastEl.getText().trim();
            Utility.showCallout2("Ticket toast: " + actualMsg, toastEl);
        } catch (Exception e) {
            Log.warn("Ticket success toast not visible within 15s: " + e.getMessage());
            sf.fail("Ticket creation toast did not appear within 15s — submit may have failed silently");
        }

        // ASSERTION 7 — toast message is not null/empty
        sf.assertFalse(actualMsg.isEmpty(),
            "Ticket success message is empty — the toast did not contain any text");

        // ASSERTION 8 — exact message match
        sf.assertEquals(actualMsg, EXPECTED_TICKET_MSG,
            "Ticket creation message mismatch. Expected: [" + EXPECTED_TICKET_MSG + "] Actual: [" + actualMsg + "]");

        // ASSERTION 9 — message must not be an error string
        sf.assertFalse(actualMsg.toLowerCase().contains("error") || actualMsg.toLowerCase().contains("fail"),
            "Ticket success message contains an error keyword: [" + actualMsg + "]");

        Log.info("Ticket Created Successfully — Message: " + actualMsg);
        Utility.showTooltip("Step 6 → Ticket Created! Message: " + actualMsg);

        sf.assertAll();
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private void assertLoginSuccess(WebDriverWait wait) {
        try {
            wait.until(driver -> !driver.getCurrentUrl().toLowerCase().contains(LOGIN_URL_FRAG));
            String url = driverR.getCurrentUrl();
            sf.assertFalse(url.toLowerCase().contains(LOGIN_URL_FRAG),
                "Login failed — still on login page after credentials entered. URL: " + url);
            Log.info("Login assertion passed — URL: " + url);
        } catch (Exception e) {
            sf.fail("Login timed out — page did not navigate away from login within 15s");
            Log.error("Login assertion timed out: " + e.getMessage());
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
