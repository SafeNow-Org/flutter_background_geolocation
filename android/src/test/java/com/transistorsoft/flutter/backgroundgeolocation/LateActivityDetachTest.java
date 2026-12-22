// Added by SafeNow (PRD-50862), not part of the original Transistorsoft package.
package com.transistorsoft.flutter.backgroundgeolocation;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;

import android.app.Activity;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import io.flutter.embedding.engine.plugins.activity.ActivityPluginBinding;
import io.flutter.plugin.common.BinaryMessenger;
import io.flutter.plugin.common.EventChannel;

/**
 * Two engines share the module: the one of an old Activity and the one of the Activity that replaced it.  They attach
 * through onReattachedToActivityForConfigChanges(), because onAttachedToActivity() needs the native SDK.
 */
public class LateActivityDetachTest {
    private final FLTBackgroundGeolocationPlugin oldPlugin = new FLTBackgroundGeolocationPlugin();
    private final FLTBackgroundGeolocationPlugin newPlugin = new FLTBackgroundGeolocationPlugin();
    private final Activity oldActivity = new Activity();
    private final Activity newActivity = new Activity();
    private final CountingStreamHandler newEngineStream = new CountingStreamHandler();

    @Before
    public void listenOnTheNewEngine() throws Exception {
        BinaryMessenger messenger = stub(BinaryMessenger.class, null);
        BackgroundGeolocationModule module = BackgroundGeolocationModule.getInstance();
        this.<List<BinaryMessenger>>read(module, "mMessengers").add(messenger);
        this.<Map<BinaryMessenger, List<EventChannel.StreamHandler>>>read(module, "mStreamHandlers")
            .put(messenger, Collections.singletonList(newEngineStream));
    }

    @After
    public void resetModule() throws Exception {
        Field instance = BackgroundGeolocationModule.class.getDeclaredField("sInstance");
        instance.setAccessible(true);
        instance.set(null, null);
    }

    @Test
    public void lateDetachOfTheOldActivityKeepsTheNewEnginesStreams() throws Exception {
        attach(oldPlugin, oldActivity);
        attach(newPlugin, newActivity);

        oldPlugin.onDetachedFromActivity();

        assertEquals(0, newEngineStream.cancelCount);
        assertSame(newActivity, currentActivity());
    }

    @Test
    public void detachOfTheCurrentActivityCancelsTheStreams() throws Exception {
        attach(newPlugin, newActivity);

        newPlugin.onDetachedFromActivity();

        assertEquals(1, newEngineStream.cancelCount);
        assertSame(null, currentActivity());
    }

    @Test
    public void detachAfterARecreationCancelsTheStreams() throws Exception {
        attach(newPlugin, oldActivity);
        newPlugin.onDetachedFromActivityForConfigChanges();
        attach(newPlugin, newActivity);

        newPlugin.onDetachedFromActivity();

        assertEquals(1, newEngineStream.cancelCount);
        assertSame(null, currentActivity());
    }

    private void attach(FLTBackgroundGeolocationPlugin plugin, Activity activity) {
        plugin.onReattachedToActivityForConfigChanges(stub(ActivityPluginBinding.class, activity));
    }

    private Activity currentActivity() throws Exception {
        return read(BackgroundGeolocationModule.getInstance(), "mActivity");
    }

    @SuppressWarnings("unchecked")
    private <T> T read(BackgroundGeolocationModule module, String name) throws Exception {
        Field field = BackgroundGeolocationModule.class.getDeclaredField(name);
        field.setAccessible(true);
        return (T) field.get(module);
    }

    /** An implementation of the interface whose getActivity() answers the given Activity. */
    private static <T> T stub(Class<T> type, Activity activity) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (proxy, method, args) -> {
            switch (method.getName()) {
                case "getActivity": return activity;
                case "hashCode": return System.identityHashCode(proxy);
                case "equals": return proxy == args[0];
                default: return null;
            }
        }));
    }

    private static class CountingStreamHandler implements EventChannel.StreamHandler {
        int cancelCount = 0;

        @Override
        public void onListen(Object arguments, EventChannel.EventSink events) { }

        @Override
        public void onCancel(Object arguments) {
            cancelCount++;
        }
    }
}
