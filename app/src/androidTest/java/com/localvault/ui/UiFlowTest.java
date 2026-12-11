package com.localvault.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.clearText;import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.typeText;
import static androidx.test.espresso.assertion.ViewAssertions.doesNotExist;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.allOf;

import android.content.Context;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.localvault.R;
import com.localvault.VaultApp;
import com.localvault.database.VaultDatabase;
import com.localvault.ui.unlock.UnlockActivity;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class UiFlowTest {

    private Context context;

    @Before
    public void setUp() {
        context = ApplicationProvider.getApplicationContext();
        VaultApp.get().repository().lock();
        context.deleteDatabase(VaultDatabase.DB_NAME);
    }

    @After
    public void tearDown() {
        VaultApp.get().repository().lock();
        context.deleteDatabase(VaultDatabase.DB_NAME);
    }

    @Test
    public void createVaultAddRecordSearchAndNeverRevealPassword() throws Exception {
        ActivityScenario<UnlockActivity> scenario = ActivityScenario.launch(UnlockActivity.class);

        onView(withId(R.id.password_input)).perform(typeText("MasterPass123"), closeSoftKeyboard());
        onView(withId(R.id.confirm_input)).perform(typeText("MasterPass123"), closeSoftKeyboard());
        onView(withId(R.id.primary_button)).perform(click());

        waitForView(R.id.record_list);

        onView(withId(R.id.add_record)).perform(click());
        waitForView(R.id.edit_name);
        onView(withId(R.id.edit_name)).perform(replaceText("GmailTest"), closeSoftKeyboard());
        onView(withId(R.id.edit_username)).perform(typeText("user@gmail.com"), closeSoftKeyboard());
        onView(withId(R.id.edit_password)).perform(typeText("TopSecret123"), closeSoftKeyboard());
        onView(withText(R.string.save)).perform(click());

        waitForView(R.id.record_list);
        waitForText("GmailTest");

        // 邮箱搜索
        onView(withId(R.id.search_input)).perform(typeText("gmail"), closeSoftKeyboard());
        waitForText("GmailTest");

        // 密码永不参与搜索
        onView(withId(R.id.search_input)).perform(clearText(),
                typeText("TopSecret123"), closeSoftKeyboard());
        waitForText(context.getString(R.string.no_results));

        onView(withId(R.id.search_input)).perform(clearText(), closeSoftKeyboard());
        waitForText("GmailTest");
        onView(withText("GmailTest")).perform(click());

        // 详情页密码默认隐藏
        waitForText(context.getString(R.string.password));
        onView(allOf(withId(R.id.field_toggle), isDisplayed())).check(matches(isDisplayed()));
        onView(withText("TopSecret123")).check(doesNotExist());

        scenario.close();
    }

    /** 等待后台密钥派生与页面跳转完成。 */
    private void waitForView(int viewId) throws Exception {
        long deadline = System.currentTimeMillis() + 20000;
        while (System.currentTimeMillis() < deadline) {
            try {
                onView(withId(viewId)).check(matches(isDisplayed()));
                return;
            } catch (Throwable t) {
                Thread.sleep(200);
            }
        }
        onView(withId(viewId)).check(matches(isDisplayed()));
    }

    /** 等待实时搜索防抖后的结果。 */
    private void waitForText(String text) throws Exception {
        long deadline = System.currentTimeMillis() + 10000;
        while (System.currentTimeMillis() < deadline) {
            try {
                onView(withText(text)).check(matches(isDisplayed()));
                return;
            } catch (Throwable t) {
                Thread.sleep(200);
            }
        }
        onView(withText(text)).check(matches(isDisplayed()));
    }
}
