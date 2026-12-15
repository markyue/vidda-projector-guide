package tv.c3s.guide.home;

public final class GuardRuleTest {
    public static void main(String[] args) {
        check(!Targets.accepts("tv.c3s.guide.live") && GuardRule.kind("tv.c3s.guide.live")==0, "no service on native player");
        String a = "demo.a", b = "demo.b";
        check(GuardRule.validKind(1) && !GuardRule.validKind(2) && !GuardRule.validKind(0) && !GuardRule.validKind(3), "kind");
        check(GuardRule.matches(1, a, true, "demo.a:id/button1", "立即退出"), "kind1 exit");
        check(GuardRule.matches(1, a, false, "demo.a:id/button2", "再逛逛"), "kind1 cancel");
        check(!GuardRule.matches(2, a, true, "demo.a:id/rl_exit", "确认退出"), "kind2 exit");
        check(!GuardRule.matches(2, a, false, "demo.a:id/rl_back", "返回观看"), "kind2 cancel");
        check(!GuardRule.matches(1, a, true, "demo.a:id/button1", "再逛逛"), "cross text1");
        check(!GuardRule.matches(1, a, false, "demo.a:id/button2", "立即退出"), "cross text2");
        check(!GuardRule.matches(2, a, true, "demo.a:id/rl_exit", "立即退出"), "cross kind");
        check(!GuardRule.matches(2, a, false, "demo.a:id/rl_back", "再逛逛"), "cross kind2");
        check(!GuardRule.matches(1, a, true, "demo.a:id/button1", "确认退出"), "cross kind back");
        check(!GuardRule.matches(1, a, true, "demo.a:id/button2", "立即退出"), "reorder");
        check(GuardRule.matches(1, a, false, "demo.a:id/button2", "再逛逛"), "reorder ok");
        check(!GuardRule.matches(1, a, true, null, "立即退出"), "missing id");
        check(!GuardRule.matches(1, a, true, "demo.a:id/button1", null), "missing text");
        check(!GuardRule.matches(1, null, true, "demo.a:id/button1", "立即退出"), "missing pkg");
        check(!GuardRule.matches(1, a, true, "demo.a:id/button1", ""), "empty text");
        check(!GuardRule.matches(1, "", true, "demo.a:id/button1", "立即退出"), "empty pkg");
        check(!GuardRule.matches(1, a, true, "demo.a:id/button1", "退出"), "wrong text");
        check(!GuardRule.matches(2, a, true, "demo.a:id/rl_exit", "登录"), "login");
        check(!GuardRule.matches(2, a, false, "demo.a:id/rl_back", "付款"), "pay");
        check(!GuardRule.matches(0, a, true, "demo.a:id/button1", "立即退出"), "bad kind0");
        check(!GuardRule.matches(3, a, true, "demo.a:id/button1", "立即退出"), "bad kind3");
        check(GuardRule.shortId(0, true) == null && GuardRule.text(3, true) == null, "bad kind null");
        check(!GuardRule.matches(1, a, true, b + ":id/button1", "立即退出"), "other pkg");
        check(!GuardRule.matches(2, a, true, b + ":id/rl_exit", "确认退出"), "other pkg2");
        check(GuardRule.viewId("", "button1") == null && GuardRule.viewId(a, "") == null, "empty id");
        check("dialog_button".equals(GuardRule.parentShortId(1)) && GuardRule.parentShortId(2) == null, "parent");
        System.out.println("GuardRuleTest OK");
    }
    private static void check(boolean condition, String name) {
        if (!condition) throw new AssertionError(name);
    }
}
