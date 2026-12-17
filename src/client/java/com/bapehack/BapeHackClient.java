    }

    public static boolean isSwingBlock(BlockState s) {
        // banery: tylko HideEntity + Ukryj Banery, niezaleznie od SwingThrough
        if (hideEntityEnabled && hideBanners
                && s.getBlock() instanceof net.minecraft.block.AbstractBannerBlock) {
            return true;
        }
        // web i trawa: tylko SwingThrough z mieczem/siekiera
        if (swingThroughEnabled && holdsWeapon()) {
            return s.isOf(Blocks.COBWEB) || s.isOf(Blocks.SHORT_GRASS) || s.isOf(Blocks.TALL_GRASS)
                    || s.isOf(Blocks.FERN) || s.isOf(Blocks.LARGE_FERN);
        }
        return false;
    }

    // ---------------- NameProtect ----------------

    public static String protectNames(String s) {
        if (!nameProtectEnabled || s == null) return s;
        String hide = nameHide;
        if (hide.isEmpty() || s.length() < hide.length()) return s;

        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc != null && mc.currentScreen instanceof BapeHackScreen) return s;

        Pattern p = namePattern;
        if (p == null || !hide.equals(patternFor)) {
            p = Pattern.compile(Pattern.quote(hide), Pattern.CASE_INSENSITIVE);
            namePattern = p;
            patternFor = hide;
        }
        return p.matcher(s).replaceAll(Matcher.quoteReplacement(nameReplace));
    }

    // ---------------- config (plik) ----------------

    private static Path configPath() {
        return FabricLoader.getInstance().getConfigDir().resolve("bapehack.properties");
    }

    public static void saveConfig() {
        Properties p = new Properties();
        p.setProperty("hideEntityEnabled", String.valueOf(hideEntityEnabled));
        p.setProperty("hideMinecarts", String.valueOf(hideMinecarts));
        p.setProperty("noMinecartHit", String.valueOf(noMinecartHit));
        p.setProperty("hidePaintings", String.valueOf(hidePaintings));
        p.setProperty("hideBanners", String.valueOf(hideBanners));
        p.setProperty("antyItemFrameEnabled", String.valueOf(antyItemFrameEnabled));
        p.setProperty("nameProtectEnabled", String.valueOf(nameProtectEnabled));
        p.setProperty("nameHide", nameHide);
        p.setProperty("nameReplace", nameReplace);
        p.setProperty("swingThroughEnabled", String.valueOf(swingThroughEnabled));
        p.setProperty("autoDripstoneEnabled", String.valueOf(autoDripstoneEnabled));
        for (int i = 0; i < binds.length; i++) {
            p.setProperty("bind" + i, String.valueOf(binds[i]));
        }
        try (OutputStream out = Files.newOutputStream(configPath())) {
            p.store(out, "BapeHack");
