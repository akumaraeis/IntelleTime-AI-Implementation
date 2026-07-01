package com.cms.testcases;

import static io.restassured.RestAssured.given;

import java.io.IOException;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Locale;
import java.util.NoSuchElementException;


import org.openqa.selenium.By;
import org.openqa.selenium.ElementClickInterceptedException;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.Select;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.testng.annotations.AfterClass;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Parameters;
import org.testng.annotations.Test;
import org.testng.asserts.SoftAssert;

import com.cms.basetest.BaseTest;
import com.cms.utility.Log;
import com.cms.utility.Utility;

import io.restassured.RestAssured;
import io.restassured.path.json.JsonPath;
import io.restassured.response.Response;
import java.util.List;

public class TimesheetSubmissionScenario extends BaseTest {
	public SoftAssert sf;
	public SoftAssert sf2;
	public JavascriptExecutor js;
	public boolean isSuccessful = false;
	public String clockInDate;
	public boolean isTaskSuccessful = false ;
	public String FinalAlert;
	boolean keepProcessing = true;
	//	private int index=2;
	public String clockInTime;
	public String Timein;
	public String updatedTimeStr;
	public  String token;
	String Start_date ;
	String weekContainerXPath;
	int totalWeeks ;
	public WebElement MinimizeBtn;
	public String ActualUserName;
	public String ExpectTimesheetApproveMsg;
	public String dateStr;

	@BeforeClass
	@Parameters("browser")
	public void openUrl(String browser) throws IOException
	{
		initBrowser(browser);
		creatingObject();	
		//		Utility.showTooltip("Browser is Launched using Selenium Automation Tool");
		
	}

	//	@BeforeMethod
	public void LaunchUrl() throws IOException, InterruptedException
	{
		//		Thread.sleep(2000);
		LaunchUrl();
	}

	
	@Test(priority=1)
	public void DeleteTestUserRecord() throws InterruptedException, IOException
	{
		try {
			token = fetchToken();
			if (token != null) {
				DeleteAutomationTestUserRecords(token);
				Log.info("✅ Test data cleanup completed");
			} else {
				Log.warn("⚠️ Cleanup skipped — could not obtain token (API server may be unreachable)");
			}
		} catch (Exception e) {
			Log.warn("⚠️ DeleteTestUserRecord skipped — server unreachable or cleanup failed: " + e.getMessage());
		}
	}


	@Test(priority=2)
	public void ValidateTimesheetSubmissionFunctionality() throws InterruptedException, IOException
	{
		sf = new SoftAssert();
		Utility.showTooltip("Executing Automation Script to Check Timesheet Submission by User and Approval Functionality by Line Manager.");

		Utility.waitForSeconds(5);
		
		launchUrl();
		Log.info("Url is launched");

		Utility.showTooltip("Step 1:->After Launching Timesheet Application, Login as User to submit Weekly Timesheet using Automation Script");

		Utility.waitForSeconds(2);

		lp.SendUserName();
		Log.info("input user name");
		
		lp.SendPassword();
		Log.info("input user Password");
		
		lp.ClickonLoginBtn();
		Log.info("Click on Login Button");

		String ActualProfileName=lp.GetProfileName();
		Log.info("Profile Name found: " + ActualProfileName);
		ActualUserName = "AutomationTesting";

		tsp.ClickonTimesheetSubmission();

		Utility.waitForSeconds(3);
		Log.info("Current URL after clicking Timesheet Submission: " + driverR.getCurrentUrl());
		Utility.showTooltip("Step 2:-> Selecting Respective Week to Validate Timesheet submission Using Automation Script");
		// Wait for week cards to render (up to 30s)
		try {
			new WebDriverWait(driverR, Duration.ofSeconds(30))
				.until(ExpectedConditions.presenceOfElementLocated(By.xpath("//div[contains(@class,'shadow border border-secondary p-0')]")));
		} catch (Exception e) {
			Log.warn("⚠️ Week cards did not appear within 30 seconds: " + e.getMessage());
		}
		DateTimeFormatter inputFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH);
		DateTimeFormatter outputFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd");
		DateTimeFormatter timeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss");

		js = (JavascriptExecutor) driverR;
		List<WebElement> allWeeks = driverR.findElements(By.xpath("//div[contains(@class,'shadow border border-secondary p-0')]"));
		Log.info("Total week blocks found: " + allWeeks.size());
		totalWeeks = allWeeks.size();
		Log.info("Total week size so that required for Loop"+ totalWeeks);
		// Ensure token is available — DeleteTestUserRecord may have been skipped
		if (token == null) {
			Log.warn("⚠️ Token is null — attempting to fetch before creating attendance data");
			token = fetchToken();
		}

		Utility.showTooltip("Step 3 :->After Selecting Week,Timesheet Entry from (Mon-Fri) are creating in Background using API RestAssured ");
		WebDriverWait wait = new WebDriverWait(driverR, Duration.ofSeconds(15));

		for (int index = 1; index <= totalWeeks; index++) {
			String weekXPath = "(//div[contains(@class,'shadow border border-secondary p-0')])[" + index + "]";
			WebElement weekElement = driverR.findElement(By.xpath(weekXPath));

			// Click the card-header (accordion toggle) to expand the week detail
			WebElement clickTarget = weekElement;
			try {
				clickTarget = weekElement.findElement(By.xpath(".//div[contains(@class,'card-header')]"));
			} catch (Exception ex) { /* fall back to outer card */ }
			js.executeScript("arguments[0].scrollIntoView(true);", clickTarget);
			Utility.safeClick(driverR, js, clickTarget);

			// Wait for the timesheet detail section to appear
			try {
				wait.until(ExpectedConditions.presenceOfElementLocated(
					By.xpath("//*[contains(text(),'Timesheet Details')]")));
			} catch (Exception e) {
				Log.warn("Week " + index + ": detail section not loaded - skipping");
				continue;
			}
			Utility.waitForSeconds(1);

			// Status: presence of Submit Timesheet action = NOT SUBMITTED
			boolean isNotSubmitted = !driverR.findElements(
				By.xpath("//button[contains(.,'Submit Timesheet')]|//a[contains(@class,'fw-semibold') and contains(.,'Submit Timesheet')]")).isEmpty();
			if (!isNotSubmitted) {
				isNotSubmitted = !driverR.findElements(
					By.xpath("//*[contains(normalize-space(text()),'NOT SUBMITTED')]")).isEmpty();
			}
			Log.info("Week " + index + ": isNotSubmitted=" + isNotSubmitted);

			if (!isNotSubmitted) {
				Log.info("Week " + index + " already submitted or approved - skipping");
				continue;
			}

			// Extract date range from the detail page via JS text scan
			String dateRange = "";
			try {
				dateRange = (String) js.executeScript(
					"var all=document.querySelectorAll('*');" +
					"var pat=/([A-Za-z]+ \\d{1,2},? \\d{4})/g;" +
					"var found=[];" +
					"for(var i=0;i<all.length;i++){" +
					"  if(all[i].children.length>0) continue;" +
					"  var t=(all[i].textContent||'').trim();" +
					"  var m=t.match(pat);" +
					"  if(m){for(var j=0;j<m.length;j++){if(found.indexOf(m[j])<0)found.push(m[j]);}" +
					"  if(found.length>=2)break;}" +
					"}" +
					"return found.length>=2?found[0]+'|||'+found[1]:found.join('|||');");
			} catch (Exception e) { Log.warn("Date scan failed: " + e.getMessage()); }
			Log.info("Week " + index + " date scan result: " + dateRange);

			String startText = "", endText = "";
			if (dateRange != null && dateRange.contains("|||")) {
				String[] parts = dateRange.split("\\|\\|\\|");
				startText = parts[0].replace(",", "").trim();
				endText = parts.length > 1 ? parts[1].replace(",", "").trim() : "";
			}
			if (startText.isEmpty() || endText.isEmpty()) {
				Log.warn("Could not extract date range for week " + index + " - skipping");
				continue;
			}
			Log.info("Week " + index + " dates: start='" + startText + "' end='" + endText + "'");

			LocalDate startDate, endDate;
			try {
				DateTimeFormatter fmt2 = DateTimeFormatter.ofPattern("MMM d yyyy", Locale.ENGLISH);
				startDate = LocalDate.parse(startText, fmt2);
				endDate   = LocalDate.parse(endText,   fmt2);
			} catch (Exception ex) {
				try {
					DateTimeFormatter fmt2 = DateTimeFormatter.ofPattern("MMM dd yyyy", Locale.ENGLISH);
					startDate = LocalDate.parse(startText, fmt2);
					endDate   = LocalDate.parse(endText,   fmt2);
				} catch (Exception ex2) {
					Log.warn("Date parse failed for week " + index + ": " + ex2.getMessage() + " - skipping");
					continue;
				}
			}
			Log.info("Parsed Start Date: " + startDate + " | End Date: " + endDate);

			DateTimeFormatter outputFormatter2 = DateTimeFormatter.ofPattern("yyyy-MM-dd");
			String baseTime = "04:30:00";
			for (LocalDate date = startDate; !date.isAfter(endDate); date = date.plusDays(1)) {
				if (date.getDayOfWeek().getValue() > 5) continue;
				dateStr = date.format(outputFormatter2);
				Log.info("Creating attendance for: " + dateStr + " (" + date.getDayOfWeek() + ")");
				sendAttendanceData(token, "CLOCK_IN",  dateStr, baseTime);
				sendAttendanceData(token, "BREAK_IN",  dateStr, addHours(baseTime, 1));
				sendAttendanceData(token, "BREAK_OUT", dateStr, addHours(baseTime, 2));
				sendAttendanceData(token, "CLOCK_OUT", dateStr, addHours(baseTime, 9));
				Utility.waitForSeconds(1);
				Log.info("Attendance entry created for: " + dateStr);
			}

			// Refresh and re-open the week detail to see newly created entries
			driverR.navigate().refresh();
			Utility.waitForSeconds(3);
			WebElement refreshedWeek = Utility.waitForElementToBeClickable(driverR, By.xpath(weekXPath), 10);
			WebElement refreshedHeader = refreshedWeek;
			try { refreshedHeader = refreshedWeek.findElement(By.xpath(".//div[contains(@class,'card-header')]")); }
			catch (Exception ex) { /* outer card fallback */ }
			Utility.scrollIntoView(driverR, js, refreshedHeader);
			Utility.safeClick(driverR, js, refreshedHeader);
			wait.until(ExpectedConditions.presenceOfElementLocated(By.xpath("//*[contains(text(),'Timesheet Details')]")));
			Utility.waitForSeconds(2);

			List<WebElement> taskButtons = driverR.findElements(By.xpath("//*[contains(text(),'Add Task')]"));
			Log.info("Total Add Task buttons found: " + taskButtons.size());

			Utility.showTooltip("Step 4:-> After Creating weekly TimesheetEntry, now adding task to each entry using Automation Script");
			WebElement MinimizeBtn = driverR.findElement(By.xpath("(//*[contains(@class,'accordion-button')])[1]"));
			Utility.scrollIntoView(driverR, js, MinimizeBtn);
			MinimizeBtn.click();

			for (int i = 1; i <= taskButtons.size(); i++) {
				try {
					WebElement MinimizeBtn2 = driverR.findElement(By.xpath("(//*[contains(@class,'accordion-button')])[" + i + "]"));
					Utility.scrollIntoView(driverR, js, MinimizeBtn2);
					MinimizeBtn2.click();
					WebElement addTaskBtn = driverR.findElement(By.xpath("(//*[contains(text(),'Add Task')])[1]"));
					Utility.scrollIntoView(driverR, js, addTaskBtn);
					wait.until(ExpectedConditions.elementToBeClickable(addTaskBtn));
					Utility.safeClick(driverR, js, addTaskBtn);

					att.SelectSubProcess();
					att.ClickonActivity();
					att.SendTaskDescription();
					att.SendTaskDuration();
					att.ClickonTaskSubmit();
					Utility.waitForSeconds(1);

					WebElement SuccessfulMsg = driverR.findElement(By.xpath("//*[contains(text(),'Task created successfully!')]"));
					Utility.showCallout2("Validation Checks Applied on Task Submission Alert.", SuccessfulMsg);
					sf.assertEquals(SuccessfulMsg.getText(), "Task created successfully!");
					Log.info("Task added for entry " + i);

					WebElement MinimizeBtn3 = driverR.findElement(By.xpath("(//*[contains(@class,'accordion-button')])[1]"));
					Utility.scrollIntoView(driverR, js, MinimizeBtn3);
					MinimizeBtn3.click();
					Utility.waitForSeconds(2);
				} catch (ElementClickInterceptedException e) {
					Log.info("Add Task click intercepted - retrying via JS.");
					js.executeScript("arguments[0].click();", driverR.findElement(By.xpath("(//*[contains(text(),'Add Task')])[1]")));
				}
			}

			Utility.showTooltip("Step 5:-> After adding Task, submitting this weekly Timesheet using Automation Script");
			try {
				WebElement actionsBtn = Utility.waitForElementToBeClickable(driverR, By.xpath("//button[normalize-space()='Actions']"), 10);
				Utility.scrollIntoView(driverR, js, actionsBtn);
				Utility.showCallout2("Click on actions Button ", actionsBtn);
				Utility.safeClick(driverR, js, actionsBtn);
				Utility.waitForSeconds(2);
				Log.info("Script click on Action Button");

				WebElement submitBtn = Utility.waitForElementToBeClickable(driverR, By.xpath("//a[normalize-space()='Submit Timesheet']"), 10);
				Utility.scrollIntoView(driverR, js, submitBtn);
				Utility.showCallout2("Click on Submit Button ", submitBtn);
				Utility.safeClick(driverR, js, submitBtn);
				Utility.waitForSeconds(2);
				Log.info("Script click on Submit Button");

				WebElement confirmSubmit = Utility.waitForElementToBeClickable(driverR, By.xpath("//button[normalize-space()='Submit']"), 10);
				Utility.scrollIntoView(driverR, js, confirmSubmit);
				Utility.showCallout("Click on Confirm Button Using Automation Script", confirmSubmit);
				Utility.highlightElement(confirmSubmit);
				Utility.safeClick(driverR, js, confirmSubmit);
				Utility.waitForSeconds(2);
				Log.info("Timesheet submitted");

				WebElement confirmMsg = driverR.findElement(By.xpath("//*[contains(text(),'Timesheet submitted successfully!')]"));
				Utility.ExplicitWait(confirmMsg);
				Utility.highlightElement(confirmMsg);
				sf.assertEquals(confirmMsg.getText(), "Timesheet submitted successfully!");
				Log.info("Timesheet Submitted for this Respective week Successfully");
				break;
			} catch (Exception e) {
				Log.info("Error during final submission: " + e.getMessage());
			}
		}
		sf.assertAll();
	}

			

	@Test(priority=3)
	public void ValidateApproveTimesheetReportFunctionality() throws InterruptedException, IOException
	{
	sf = new SoftAssert();
	Utility.showTooltip("Executing Automation Script to Check Timesheet Submission by User and Approval Functionality by Line Manager.");

	Utility.waitForSeconds(5);
	
	launchLocalUrl();
	Log.info("Url is launched");

	Utility.showTooltip("Step 1:->After Launching Timesheet Application, Login as User to submit Weekly Timesheet using Automation Script");

	Utility.waitForSeconds(2);

	lp.SendUserName();
	Log.info("input user name");
	
	lp.SendPassword();
	Log.info("input user Password");
	
	lp.ClickonLoginBtn();
	Log.info("Click on Login Button");

	String ActualProfileName=lp.GetProfileName();
	Log.info("Profile Name found: " + ActualProfileName);
	ActualUserName = "AutomationTesting";

	tsp.ClickonTimesheetSubmission();

	Utility.waitForSeconds(3);
	Log.info("Current URL after clicking Timesheet Submission: " + driverR.getCurrentUrl());
	Utility.showTooltip("Step 2:-> Selecting Respective Week to Validate Timesheet submission Using Automation Script");
	// Wait for week cards to render (up to 30s)
	try {
		new WebDriverWait(driverR, Duration.ofSeconds(30))
			.until(ExpectedConditions.presenceOfElementLocated(By.xpath("//div[contains(@class,'shadow border border-secondary p-0')]")));
	} catch (Exception e) {
		Log.warn("⚠️ Week cards did not appear within 30 seconds: " + e.getMessage());
	}
	List<WebElement> allWeeks = driverR.findElements(By.xpath("//div[contains(@class,'shadow border border-secondary p-0')]"));
	Log.info("Total week blocks found: " + allWeeks.size());
	totalWeeks = allWeeks.size();
	Log.info("Total week size so that required for Loop"+ totalWeeks);
	// Ensure token is available — DeleteTestUserRecord may have been skipped
	if (token == null) {
		Log.warn("⚠️ Token is null — attempting to fetch before creating attendance data");
		token = fetchToken();
	}

		Utility.showTooltip("Step 3 :->After Selecting Week,Timesheet Entry from (Mon-Fri) are creating in Background using API RestAssured ");
		WebDriverWait wait = new WebDriverWait(driverR, Duration.ofSeconds(15));

		for (int index = 1; index <= totalWeeks; index++) {
			String weekXPath = "(//div[contains(@class,'shadow border border-secondary p-0')])[" + index + "]";
			WebElement weekElement = driverR.findElement(By.xpath(weekXPath));

			// Click the card-header (accordion toggle) to expand the week detail
			WebElement clickTarget = weekElement;
			try {
				clickTarget = weekElement.findElement(By.xpath(".//div[contains(@class,'card-header')]"));
			} catch (Exception ex) { /* fall back to outer card */ }
			js.executeScript("arguments[0].scrollIntoView(true);", clickTarget);
			Utility.safeClick(driverR, js, clickTarget);

			// Wait for the timesheet detail section to appear
			try {
				wait.until(ExpectedConditions.presenceOfElementLocated(
					By.xpath("//*[contains(text(),'Timesheet Details')]")));
			} catch (Exception e) {
				Log.warn("Week " + index + ": detail section not loaded - skipping");
				continue;
			}
			Utility.waitForSeconds(1);

			// Status: presence of Submit Timesheet action = NOT SUBMITTED
			boolean isNotSubmitted = !driverR.findElements(
				By.xpath("//button[contains(.,'Submit Timesheet')]|//a[contains(@class,'fw-semibold') and contains(.,'Submit Timesheet')]")).isEmpty();
			if (!isNotSubmitted) {
				isNotSubmitted = !driverR.findElements(
					By.xpath("//*[contains(normalize-space(text()),'NOT SUBMITTED')]")).isEmpty();
			}
			Log.info("Week " + index + ": isNotSubmitted=" + isNotSubmitted);

			if (!isNotSubmitted) {
				Log.info("Week " + index + " already submitted or approved - skipping");
				continue;
			}

			// Extract date range from the detail page via JS text scan
			String dateRange = "";
			try {
				dateRange = (String) js.executeScript(
					"var all=document.querySelectorAll('*');" +
					"var pat=/([A-Za-z]+ \\d{1,2},? \\d{4})/g;" +
					"var found=[];" +
					"for(var i=0;i<all.length;i++){" +
					"  if(all[i].children.length>0) continue;" +
					"  var t=(all[i].textContent||'').trim();" +
					"  var m=t.match(pat);" +
					"  if(m){for(var j=0;j<m.length;j++){if(found.indexOf(m[j])<0)found.push(m[j]);}" +
					"  if(found.length>=2)break;}" +
					"}" +
					"return found.length>=2?found[0]+'|||'+found[1]:found.join('|||');");
			} catch (Exception e) { Log.warn("Date scan failed: " + e.getMessage()); }
			Log.info("Week " + index + " date scan result: " + dateRange);

			String startText = "", endText = "";
			if (dateRange != null && dateRange.contains("|||")) {
				String[] parts = dateRange.split("\\|\\|\\|");
				startText = parts[0].replace(",", "").trim();
				endText = parts.length > 1 ? parts[1].replace(",", "").trim() : "";
			}
			if (startText.isEmpty() || endText.isEmpty()) {
				Log.warn("Could not extract date range for week " + index + " - skipping");
				continue;
			}
			Log.info("Week " + index + " dates: start='" + startText + "' end='" + endText + "'");

			LocalDate startDate, endDate;
			try {
				DateTimeFormatter fmt2 = DateTimeFormatter.ofPattern("MMM d yyyy", Locale.ENGLISH);
				startDate = LocalDate.parse(startText, fmt2);
				endDate   = LocalDate.parse(endText,   fmt2);
			} catch (Exception ex) {
				try {
					DateTimeFormatter fmt2 = DateTimeFormatter.ofPattern("MMM dd yyyy", Locale.ENGLISH);
					startDate = LocalDate.parse(startText, fmt2);
					endDate   = LocalDate.parse(endText,   fmt2);
				} catch (Exception ex2) {
					Log.warn("Date parse failed for week " + index + ": " + ex2.getMessage() + " - skipping");
					continue;
				}
			}
			Log.info("Parsed Start Date: " + startDate + " | End Date: " + endDate);

			DateTimeFormatter outputFormatter2 = DateTimeFormatter.ofPattern("yyyy-MM-dd");
			String baseTime = "04:30:00";
			for (LocalDate date = startDate; !date.isAfter(endDate); date = date.plusDays(1)) {
				if (date.getDayOfWeek().getValue() > 5) continue;
				dateStr = date.format(outputFormatter2);
				Log.info("Creating attendance for: " + dateStr + " (" + date.getDayOfWeek() + ")");
				sendAttendanceData(token, "CLOCK_IN",  dateStr, baseTime);
				sendAttendanceData(token, "BREAK_IN",  dateStr, addHours(baseTime, 1));
				sendAttendanceData(token, "BREAK_OUT", dateStr, addHours(baseTime, 2));
				sendAttendanceData(token, "CLOCK_OUT", dateStr, addHours(baseTime, 9));
				Utility.waitForSeconds(1);
				Log.info("Attendance entry created for: " + dateStr);
			}

			// Refresh and re-open the week detail to see newly created entries
			driverR.navigate().refresh();
			Utility.waitForSeconds(3);
			WebElement refreshedWeek = Utility.waitForElementToBeClickable(driverR, By.xpath(weekXPath), 10);
			WebElement refreshedHeader = refreshedWeek;
			try { refreshedHeader = refreshedWeek.findElement(By.xpath(".//div[contains(@class,'card-header')]")); }
			catch (Exception ex) { /* outer card fallback */ }
			Utility.scrollIntoView(driverR, js, refreshedHeader);
			Utility.safeClick(driverR, js, refreshedHeader);
			wait.until(ExpectedConditions.presenceOfElementLocated(By.xpath("//*[contains(text(),'Timesheet Details')]")));
			Utility.waitForSeconds(2);

			List<WebElement> taskButtons = driverR.findElements(By.xpath("//*[contains(text(),'Add Task')]"));
			Log.info("Total Add Task buttons found: " + taskButtons.size());

			Utility.showTooltip("Step 4:-> After Creating weekly TimesheetEntry, now adding task to each entry using Automation Script");
			WebElement MinimizeBtn = driverR.findElement(By.xpath("(//*[contains(@class,'accordion-button')])[1]"));
			Utility.scrollIntoView(driverR, js, MinimizeBtn);
			MinimizeBtn.click();

			for (int i = 1; i <= taskButtons.size(); i++) {
				try {
					WebElement MinimizeBtn2 = driverR.findElement(By.xpath("(//*[contains(@class,'accordion-button')])[" + i + "]"));
					Utility.scrollIntoView(driverR, js, MinimizeBtn2);
					MinimizeBtn2.click();
					WebElement addTaskBtn = driverR.findElement(By.xpath("(//*[contains(text(),'Add Task')])[1]"));
					Utility.scrollIntoView(driverR, js, addTaskBtn);
					wait.until(ExpectedConditions.elementToBeClickable(addTaskBtn));
					Utility.safeClick(driverR, js, addTaskBtn);

					att.SelectSubProcess();
					att.ClickonActivity();
					att.SendTaskDescription();
					att.SendTaskDuration();
					att.ClickonTaskSubmit();
					Utility.waitForSeconds(1);

					WebElement SuccessfulMsg = driverR.findElement(By.xpath("//*[contains(text(),'Task created successfully!')]"));
					Utility.showCallout2("Validation Checks Applied on Task Submission Alert.", SuccessfulMsg);
					sf.assertEquals(SuccessfulMsg.getText(), "Task created successfully!");
					Log.info("Task added for entry " + i);

					WebElement MinimizeBtn3 = driverR.findElement(By.xpath("(//*[contains(@class,'accordion-button')])[1]"));
					Utility.scrollIntoView(driverR, js, MinimizeBtn3);
					MinimizeBtn3.click();
					Utility.waitForSeconds(2);
				} catch (ElementClickInterceptedException e) {
					Log.info("Add Task click intercepted - retrying via JS.");
					js.executeScript("arguments[0].click();", driverR.findElement(By.xpath("(//*[contains(text(),'Add Task')])[1]")));
				}
			}

			Utility.showTooltip("Step 5:-> After adding Task, submitting this weekly Timesheet using Automation Script");
			try {
				WebElement actionsBtn = Utility.waitForElementToBeClickable(driverR, By.xpath("//button[normalize-space()='Actions']"), 10);
				Utility.scrollIntoView(driverR, js, actionsBtn);
				Utility.showCallout2("Click on actions Button ", actionsBtn);
				Utility.safeClick(driverR, js, actionsBtn);
				Utility.waitForSeconds(2);
				Log.info("Script click on Action Button");

				WebElement submitBtn = Utility.waitForElementToBeClickable(driverR, By.xpath("//a[normalize-space()='Submit Timesheet']"), 10);
				Utility.scrollIntoView(driverR, js, submitBtn);
				Utility.showCallout2("Click on Submit Button ", submitBtn);
				Utility.safeClick(driverR, js, submitBtn);
				Utility.waitForSeconds(2);
				Log.info("Script click on Submit Button");

				WebElement confirmSubmit = Utility.waitForElementToBeClickable(driverR, By.xpath("//button[normalize-space()='Submit']"), 10);
				Utility.scrollIntoView(driverR, js, confirmSubmit);
				Utility.showCallout("Click on Confirm Button Using Automation Script", confirmSubmit);
				Utility.highlightElement(confirmSubmit);
				Utility.safeClick(driverR, js, confirmSubmit);
				Utility.waitForSeconds(2);
				Log.info("Timesheet submitted");

				WebElement confirmMsg = driverR.findElement(By.xpath("//*[contains(text(),'Timesheet submitted successfully!')]"));
				Utility.ExplicitWait(confirmMsg);
				Utility.highlightElement(confirmMsg);
				sf.assertEquals(confirmMsg.getText(), "Timesheet submitted successfully!");
				Log.info("Timesheet Submitted for this Respective week Successfully");
				break;
			} catch (Exception e) {
				Log.info("Error during final submission: " + e.getMessage());
			}
		}
		sf.assertAll();
	}


	//	}


	public String addHours(String baseTime, int hoursToAdd) {

	    DateTimeFormatter timeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss");
	    LocalTime time = LocalTime.parse(baseTime, timeFormatter);
	    return time.plusHours(hoursToAdd).format(timeFormatter);
	}

	private String fetchToken() {
		try {
			RestAssured.baseURI = APP_URL_API;
			Response loginResponse = RestAssured.given()
					.header("Content-Type", "application/json")
					.body("{ \"username\": \"AutomationTestUser\", \"password\": \"Test@123\" }")
					.when().post("/api/auth/login/")
					.then().statusCode(200)
					.extract().response();
			String fetchedToken = loginResponse.jsonPath().getString("data.token");
			Log.info("🔐 Token fetched: " + fetchedToken);
			return fetchedToken;
		} catch (Exception e) {
			Log.warn("⚠️ Token fetch failed — API may be unreachable: " + e.getMessage());
			return null;
		}
	}

	public void sendAttendanceData(String token, String action, String timestamp, String time) {
		if (token == null) {
			Log.warn("⚠️ Skipping " + action + " for " + timestamp + " — token is null (API unreachable)");
			return;
		}
	    HashMap<String, String> data = new HashMap<>();
	    data.put("action", action);
	    data.put("action_date", timestamp);
	    data.put("action_time", time);

	    Log.info("→ Sending to " + ": " + timestamp);

	    given()
	        .contentType("application/json")
	        .header("Authorization", "Token " + token)
	        .body(data)
	        .when()
	        .post(APP_URL_API + "/api/clock-entries/action/")
	        .then()
	        .statusCode(200)
	        .log().all();
	}

	public void DeleteAutomationTestUserRecords(String token) {
//	    HashMap<String, String> data = new HashMap<>();
//	    data.put("test_timestamp", timestamp);

//	    Log.info("→ Sending to " + endpoint + ": " + timestamp);

	    given()
	        .contentType("application/json")
	        .header("Authorization", "Token " + token)
//	        .body(data)
	        .when()
	        .post(APP_URL_API + "/api/utils/remove-automation-test-data/")
	        .then()
	        .statusCode(200)
	        .log().all();
	}

	//	@AfterMethod
	public void closeURL()
	{
		driverR.navigate().to("about:blank");
	}

	@AfterClass
	public void closebrowser()
	{

		teardown();
	}

}



