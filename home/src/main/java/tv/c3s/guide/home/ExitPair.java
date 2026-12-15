package tv.c3s.guide.home;
final class ExitPair {
    private ExitPair() {}

    private static final String GIT_PKG = "com.gitvdemo.video";
    private static final String GIT_AREA = GIT_PKG + ":id/epg_exit_app_layout_content";
    private static final String GIT_EXIT_ID = GIT_PKG + ":id/epg_exit_app_exit";
    private static final String GIT_STAY_ID = GIT_PKG + ":id/epg_exit_app_cancel";
    private static final String GIT_EXIT_TEXT_1 = "退出不看了";
    private static final String GIT_EXIT_TEXT_2 = "立刻退出";
    private static final String GIT_STAY_TEXT = "再看一会儿";

    private static final String HUNAN_PKG = "com.hunantv.license";
    private static final String HUNAN_AREA = HUNAN_PKG + ":id/channel_dialog_exit_area";
    private static final String HUNAN_EXIT_ID = HUNAN_PKG + ":id/channel_dialog_exit_recommend_exit_stv";
    private static final String HUNAN_STAY_ID = HUNAN_PKG + ":id/channel_dialog_exit_recommend_watch_more_stv";
    private static final String HUNAN_EXIT_TEXT = "狠心退出";
    private static final String HUNAN_STAY_TEXT = "再看一会";

    static String area(String pkg) {
        if (GIT_PKG.equals(pkg)) {
            return GIT_AREA;
        }
        if (HUNAN_PKG.equals(pkg)) {
            return HUNAN_AREA;
        }
        return null;
    }

    static int pick(String pkg, String parentId,
                    String aId, String aText, String bId, String bText) {
        if (GIT_PKG.equals(pkg) && GIT_AREA.equals(parentId)) {
            return match(GIT_EXIT_ID, GIT_EXIT_TEXT_1, GIT_EXIT_TEXT_2,
                    GIT_STAY_ID, GIT_STAY_TEXT, aId, aText, bId, bText);
        }
        if (HUNAN_PKG.equals(pkg) && HUNAN_AREA.equals(parentId)) {
            return match(HUNAN_EXIT_ID, HUNAN_EXIT_TEXT, null,
                    HUNAN_STAY_ID, HUNAN_STAY_TEXT, aId, aText, bId, bText);
        }
        return -1;
    }

    private static int match(String exitId, String exitText1, String exitText2,
                             String stayId, String stayText,
                             String aId, String aText, String bId, String bText) {
        final int exitIndex;
        final String exitActualText;
        final String stayActualId;
        final String stayActualText;
        if (exitId.equals(aId)) {
            exitIndex = 0;
            exitActualText = aText;
            stayActualId = bId;
            stayActualText = bText;
        } else if (exitId.equals(bId)) {
            exitIndex = 1;
            exitActualText = bText;
            stayActualId = aId;
            stayActualText = aText;
        } else {
            return -1;
        }
        if (!isExitText(exitActualText, exitText1, exitText2)) {
            return -1;
        }
        if (!stayId.equals(stayActualId) || !stayText.equals(stayActualText)) {
            return -1;
        }
        return exitIndex;
    }

    private static boolean isExitText(String actual, String exitText1, String exitText2) {
        return exitText1.equals(actual) || (exitText2 != null && exitText2.equals(actual));
    }
}
