package tv.c3s.guide.home;

import org.junit.Test;
import tv.c3s.guide.forecast.*;

public final class ChecksTest {
    @Test public void citytest() throws Exception { CityTest.main(new String[]{System.getProperty("suiteRoot")+"/shared-assets/cities.tsv"}); }
    @Test public void commandlayouttest() throws Exception { CommandLayoutTest.main(new String[0]); }
    @Test public void commandtest() throws Exception { CommandTest.main(new String[0]); }
    @Test public void crosslayouttest() throws Exception { CrossLayoutTest.main(new String[0]); }
    @Test public void exitpairtest() throws Exception { ExitPairTest.main(new String[0]); }
    @Test public void exittest() throws Exception { ExitTest.main(new String[0]); }
    @Test public void guardruletest() throws Exception { GuardRuleTest.main(new String[0]); }
    @Test public void hintrowstest() throws Exception { HintRowsTest.main(new String[0]); }
    @Test public void matchtest() throws Exception { MatchTest.main(new String[0]); }
    @Test public void pacetest() throws Exception { PaceTest.main(new String[0]); }
    @Test public void promptlayouttest() throws Exception { PromptLayoutTest.main(new String[0]); }
    @Test public void reducedtest() throws Exception { ReducedTest.main(new String[0]); }
    @Test public void rulestest() throws Exception { RulesTest.main(new String[0]); }
    @Test public void skytest() throws Exception { SkyTest.main(new String[0]); }
    @Test public void vodroutetest() throws Exception { VodRouteTest.main(new String[0]); }
    @Test public void watchroutestest() throws Exception { WatchRoutesTest.main(new String[0]); }
    @Test public void windowtest() throws Exception { WindowTest.main(new String[0]); }
}
