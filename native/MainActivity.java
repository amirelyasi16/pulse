package com.pulse.player;

import android.os.Bundle;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
    @Override
    public void onCreate(Bundle b) {
        registerPlugin(PulseMusicPlugin.class);
        super.onCreate(b);
    }
}
