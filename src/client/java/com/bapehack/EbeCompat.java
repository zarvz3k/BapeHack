package com.bapehack;

import net.minecraft.text.Text;

import java.util.Map;
import java.util.Properties;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

public class EbeCompat implements Consumer<Runnable>, BiConsumer<Properties, Map<String, Text>> {
    @Override
    public void accept(Runnable reloader) {
    }

    @Override
    public void accept(Properties overrides, Map<String, Text> reasons) {
        overrides.setProperty("render_enhanced_signs", "false");
        reasons.put("render_enhanced_signs", Text.literal("BapeHack: ukrywanie tabliczek wymaga wylaczenia tej opcji"));
    }
}
