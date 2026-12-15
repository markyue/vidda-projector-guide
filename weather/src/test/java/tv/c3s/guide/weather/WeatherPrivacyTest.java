package tv.c3s.guide.weather;

import android.content.Context;
import android.content.pm.PermissionInfo;
import java.io.*;
import java.util.*;
import org.json.JSONObject;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import tv.c3s.guide.forecast.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class WeatherPrivacyTest {
    @Test public void cityTablesAndPermissionAgree() throws Exception {
        Context app=RuntimeEnvironment.getApplication();
        CityBook cities=CityBook.read(app.getAssets().open("cities.tsv"));
        assertEquals(34,cities.areas.size());
        assertTrue(cities.size()>330);assertFalse(CityBook.enabled(CityBook.ASK));
        assertFalse(CityBook.enabled(CityBook.OFF));
        assertEquals(app.getPackageName(),Sky.PROVIDER);
        PermissionInfo p=app.getPackageManager().getPermissionInfo(Sky.PROVIDER+".permission.BRIEF",0);
        assertEquals(PermissionInfo.PROTECTION_SIGNATURE,p.getProtection());
        File root=new File(System.getProperty("suiteRoot"));
        assertArrayEquals(java.nio.file.Files.readAllBytes(new File(root,"shared-assets/cities.tsv").toPath()),
                app.getAssets().open("cities.tsv").readAllBytes());
    }
    @Test public void noAutomaticGeolocationFallback()throws Exception{
        List<String> requests=new ArrayList<>();
        WeatherFetch fetch=new WeatherFetch(url->{requests.add(url);return new JSONObject();});
        assertNull(fetch.read(Collections.emptyMap()));
        assertNull(fetch.read(Collections.singletonMap("city","Demo")));
        assertTrue(requests.isEmpty());
        Map<String,Object> config=new HashMap<>();
        config.put("city","Demo");config.put("latE1",0);config.put("lonE1",0);
        assertNull(fetch.read(config)); // Fake API did not provide a valid grid point.
        assertEquals(1,requests.size());assertTrue(requests.get(0).startsWith("https://api.open-meteo.com/"));
        assertFalse(requests.get(0).contains("Demo"));
        assertNull(fetch.read());
        assertEquals(2,requests.size());assertTrue(requests.get(1).startsWith("https://ipwho.is/"));
        fetch.cancel();
        assertThrows(IOException.class,()->fetch.read(config));
        assertEquals(2,requests.size());
    }
}
