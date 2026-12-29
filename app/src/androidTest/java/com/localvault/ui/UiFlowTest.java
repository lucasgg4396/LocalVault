package com.localvault.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.doesNotExist;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.not;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import static org.junit.Assume.assumeTrue;

import android.content.Context;
import android.view.View;
import android.widget.Spinner;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.espresso.UiController;
import androidx.test.espresso.ViewAction;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.localvault.R;
import com.localvault.VaultApp;
import com.localvault.crypto.BiometricKeyManager;
import com.localvault.database.VaultDatabase;
import com.localvault.model.VaultRecord;
import com.localvault.ui.unlock.UnlockActivity;

import org.hamcrest.Matcher;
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

        onView(withId(R.id.password_input)).perform(replaceText("MasterPass123"), closeSoftKeyboard());
        onView(withId(R.id.confirm_input)).perform(replaceText("MasterPass123"), closeSoftKeyboard());
        onView(withId(R.id.primary_button)).perform(click());

        waitForView(R.id.record_list);

        onView(withId(R.id.add_record)).perform(click());
        waitForView(R.id.edit_topic);
        onView(withId(R.id.edit_topic)).perform(replaceText("GmailTest"), closeSoftKeyboard());
        onView(withId(R.id.edit_login_name)).perform(replaceText("user@gmail.com"), closeSoftKeyboard());
        onView(withId(R.id.edit_password)).perform(replaceText("TopSecret123"), closeSoftKeyboard());
        onView(withText(R.string.save)).perform(click());

        waitForView(R.id.record_list);
        waitForText("GmailTest");

        // 邮箱搜索
        onView(withId(R.id.search_input)).perform(replaceText("gmail"), closeSoftKeyboard());
        waitForText("GmailTest");

        // 密码永不参与搜索
        onView(withId(R.id.search_input)).perform(replaceText("TopSecret123"), closeSoftKeyboard());
        waitForText(context.getString(R.string.no_results));

        onView(withId(R.id.search_input)).perform(replaceText(""), closeSoftKeyboard());
        waitForText("GmailTest");
        onView(withText("GmailTest")).perform(click());

        // 详情页密码默认隐藏
        waitForText(context.getString(R.string.password));
        onView(allOf(withId(R.id.field_toggle), isDisplayed())).check(matches(isDisplayed()));
        onView(withText("TopSecret123")).check(doesNotExist());

        scenario.close();
    }

    /** 主密码最小 4 位；不合规字符显示红字提示。 */
    @Test
    public void masterPasswordAllowsFourCharactersAndRejectsInvalidChars() throws Exception {
        ActivityScenario<UnlockActivity> scenario = ActivityScenario.launch(UnlockActivity.class);

        onView(withId(R.id.password_input)).perform(replaceText("Ab-12"), closeSoftKeyboard());
        onView(withText(R.string.password_invalid_chars)).check(matches(isDisplayed()));
        onView(withId(R.id.password_input)).perform(replaceText("Ab1"), closeSoftKeyboard());
        onView(withText(R.string.password_too_short)).check(matches(isDisplayed()));
        onView(withId(R.id.password_input)).perform(replaceText("Ab12"), closeSoftKeyboard());
        onView(withId(R.id.password_error)).check(matches(not(isDisplayed())));
        onView(withId(R.id.confirm_input)).perform(replaceText("Ab12"), closeSoftKeyboard());
        onView(withId(R.id.primary_button)).perform(click());

        waitForView(R.id.record_list);
        assertTrue(VaultApp.get().repository().verifyMasterPassword("Ab12".toCharArray()));

        scenario.close();
    }

    /** 诊断：指纹 Keystore 密钥能否创建并初始化 Cipher。 */
    @Test
    public void biometricKeyCreationWorks() throws Exception {
        BiometricKeyManager manager = new BiometricKeyManager(context);
        assumeTrue(manager.isBiometricAvailable());
        try {
            manager.createKey();
            assertNotNull(manager.beginEncrypt());
        } catch (Exception e) {
            fail(e.getClass().getName() + ": " + e.getMessage());
        } finally {
            manager.clearWrapping();
        }
    }

    /** 新增字段：APP/网站标记、密钥、两步验证、状态、注册时间与密码字符限制。 */
    @Test
    public void newRecordFieldsAreEditableAndDisplayed() throws Exception {
        ActivityScenario<UnlockActivity> scenario = ActivityScenario.launch(UnlockActivity.class);

        onView(withId(R.id.password_input)).perform(replaceText("MasterPass123"), closeSoftKeyboard());
        onView(withId(R.id.confirm_input)).perform(replaceText("MasterPass123"), closeSoftKeyboard());
        onView(withId(R.id.primary_button)).perform(click());

        waitForView(R.id.record_list);
        onView(withId(R.id.add_record)).perform(click());
        waitForView(R.id.edit_topic);

        onView(withId(R.id.edit_topic)).perform(replaceText("新字段主题"), closeSoftKeyboard());

        onView(withId(R.id.edit_app)).perform(scrollTo(), replaceText("微信"), closeSoftKeyboard());
        onView(withId(R.id.edit_website)).perform(scrollTo(),
                replaceText("https://example.com"), closeSoftKeyboard());
        onView(withId(R.id.edit_login_name)).perform(scrollTo(),
                replaceText("login@example.com"), closeSoftKeyboard());
        onView(withId(R.id.edit_password)).perform(scrollTo(),
                replaceText("Abc-123"), closeSoftKeyboard());
        // 不合规字符不再静默过滤，而是在输入框下方红字提示并阻止保存
        onView(withText(R.string.password_invalid_chars)).check(matches(isDisplayed()));
        onView(withId(R.id.edit_password)).perform(scrollTo(),
                replaceText("Abc123"), closeSoftKeyboard());
        onView(withText(R.string.password_invalid_chars)).check(matches(not(isDisplayed())));
        onView(withId(R.id.edit_secret)).perform(scrollTo(),
                replaceText("任意/密钥-格式"), closeSoftKeyboard());
        onView(withId(R.id.edit_two_factor)).perform(scrollTo(),
                replaceText("Authenticator"), closeSoftKeyboard());
        onView(withId(R.id.edit_two_factor_secret)).perform(scrollTo(),
                replaceText("SECRET123"), closeSoftKeyboard());
        onView(withId(R.id.edit_two_factor_recovery)).perform(scrollTo(),
                replaceText("RECOVERY-1"), closeSoftKeyboard());
        onView(withId(R.id.edit_registered_at)).perform(scrollTo(),
                replaceText("2020-01-02"), closeSoftKeyboard());
        onView(withId(R.id.edit_status)).perform(scrollTo(), selectSpinnerItem(1));
        // 分类放在最后填写，避免下拉建议干扰后续控件操作
        onView(withId(R.id.edit_category)).perform(scrollTo(),
                replaceText("社交"), closeSoftKeyboard());

        onView(withText(R.string.save)).perform(click());

        waitForView(R.id.record_list);
        waitForText("新字段主题");
        onView(withText("新字段主题")).perform(click());

        waitForText(context.getString(R.string.secret_key));
        onView(withText("微信")).check(matches(isDisplayed()));
        onView(withText("https://example.com")).check(matches(isDisplayed()));
        onView(withText("Authenticator")).check(matches(isDisplayed()));
        onView(withText("已删除")).perform(scrollTo()).check(matches(isDisplayed()));

        // 密钥默认隐藏
        onView(withText("任意/密钥-格式")).check(doesNotExist());

        // 密码输入过滤器应剔除不允许的 '-'，新字段应完整保存
        VaultRecord saved = VaultApp.get().repository().listRecords().get(0);
        assertEquals("Abc123", saved.password);
        assertEquals("任意/密钥-格式", saved.secret);
        assertEquals("Authenticator", saved.twoFactor);
        assertEquals(VaultRecord.STATUS_DELETED, saved.status);
        assertEquals("2020-01-02", saved.registeredAt);

        // 导出时“使用主密码加密”依赖的主密码校验
        assertTrue(VaultApp.get().repository().verifyMasterPassword("MasterPass123".toCharArray()));
        boolean wrongAccepted;
        try {
            wrongAccepted = VaultApp.get().repository().verifyMasterPassword("WrongPass123".toCharArray());
        } catch (java.security.GeneralSecurityException e) {
            wrongAccepted = false;
        }
        assertFalse(wrongAccepted);

        scenario.close();
    }

    /** 小屏真机上点击底部 Spinner 可能落到导航栏，这里直接设置选中项。 */
    private static ViewAction selectSpinnerItem(final int index) {
        return new ViewAction() {
            @Override
            public Matcher<View> getConstraints() {
                return isAssignableFrom(Spinner.class);
            }

            @Override
            public String getDescription() {
                return "set spinner selection to " + index;
            }

            @Override
            public void perform(UiController uiController, View view) {
                ((Spinner) view).setSelection(index);
            }
        };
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
