package tv.c3s.guide.home;

/** Strict exit sheets. Their owners are known; no fallback to a generic label. */
final class GuardRule {
    static final String BILI="com.xiaodianshi.tv.yst";
    static final String MAIN=BILI+".ui.main.MainActivity";
    static final String RETURN=BILI+".ui.channelReturn.ChannelReturnVisitMultiDialogV2";
    static boolean sheet(String pkg,String cls){
        return (BILI.equals(pkg) && RETURN.equals(cls));
    }
    static int kind(String pkg){return BILI.equals(pkg)?1:0;}
    static boolean entry(String pkg,String cls){
        return (BILI.equals(pkg) && MAIN.equals(cls));
    }
    private GuardRule() {}
    public static boolean validKind(int kind) { return kind == 1; }
    public static String shortId(int kind, boolean exit) {
        if (kind == 1) return exit ? "button1" : "button2";
        return null;
    }
    public static String text(int kind, boolean exit) {
        if (kind == 1) return exit ? "立即退出" : "再逛逛";
        return null;
    }
    public static String parentShortId(int kind) { return kind == 1 ? "dialog_button" : null; }
    public static String viewId(String pkg, String shortId) {
        if (pkg == null || pkg.isEmpty() || shortId == null || shortId.isEmpty()) return null;
        return pkg + ":id/" + shortId;
    }
    public static boolean matches(int kind, String pkg, boolean exit, String fullId, CharSequence label) {
        if (!validKind(kind) || fullId == null || label == null) return false;
        String expected = viewId(pkg, shortId(kind, exit));
        return expected != null && expected.equals(fullId) && text(kind, exit).equals(label.toString());
    }
}
