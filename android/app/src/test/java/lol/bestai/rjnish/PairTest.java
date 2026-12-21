package lol.bestai.rjnish;

import android.os.Looper;
import androidx.work.WorkManager;
import java.util.concurrent.TimeUnit;
import java.time.Duration;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "w360dp-h780dp-xxhdpi")
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
public class PairTest {
    private void settle() throws InterruptedException {
        for (int i=0;i<15;i++) {
            Thread.sleep(15);
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(55));
        }
    }
    private void draw(android.view.View v, String name) throws Exception {
        settle();
        var image = android.graphics.Bitmap.createBitmap(v.getWidth(),v.getHeight(),android.graphics.Bitmap.Config.ARGB_8888);
        v.draw(new android.graphics.Canvas(image));
        var dir = new java.io.File("build/sky");
        dir.mkdirs();
        try(var out = new java.io.FileOutputStream(new java.io.File(dir, name+".png"))) {
            image.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);
        }
        image.recycle();
    }
    @Test public void opensUnpaired() throws Exception {
        var app=RuntimeEnvironment.getApplication();
        org.junit.Assert.assertEquals("org.skybridge.companion",app.getPackageName());
        org.junit.Assert.assertFalse(lol.bestai.rjnish.data.BridgeLink.INSTANCE.getReady());
        try(var activity=Robolectric.buildActivity(MainActivity.class).setup()){
            draw(activity.get().getWindow().getDecorView(),"Pairing");
        }
    }
}
