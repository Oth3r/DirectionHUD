package one.oth3r.directionhud.common;

import one.oth3r.directionhud.DirectionHUD;
import one.oth3r.directionhud.common.assets.DColors;
import one.oth3r.directionhud.common.files.FileData;
import one.oth3r.directionhud.common.hud.Hud;
import one.oth3r.directionhud.common.utils.*;
import one.oth3r.directionhud.common.utils.Helper.Enums;
import one.oth3r.directionhud.common.utils.Helper.*;
import one.oth3r.directionhud.common.utils.Helper.Command.Suggester;
import one.oth3r.directionhud.utils.DPlayer;
import one.oth3r.directionhud.utils.Utl;
import one.oth3r.directionhud.utils.CTxT;
import one.oth3r.otterlib.chat.click.ClickAction;
import one.oth3r.otterlib.chat.click.ClickActions;
import one.oth3r.otterlib.chat.hover.HoverAction;

import java.util.*;
import java.util.stream.Collectors;

public class DHud {
    public static final Lang LANG = new Lang("dhud.");

    public static void CMDExecutor(DPlayer player, String[] args) {
        if (args.length == 0) {
            UI(player);
            return;
        }
        String type = args[0].toLowerCase();
        String[] trimmedArgs = Helper.trimStart(args, 1);
        switch (type) {
            case "inbox" -> { if (Helper.checkEnabled(player).destination()) inbox.CMDExecutor(player,trimmedArgs); }
            case "color" -> preset.colorCMDExecutor(player,trimmedArgs);
            case "presets", "preset" -> preset.CMDExecutor(player,trimmedArgs);
            case "reload" -> {
                // make sure the player can reload
                if (Helper.checkEnabled(player).reload()) reload(player);
            }
            // hud and dest redirect
            case "dest", "destination" -> Destination.commandExecutor.logic(player,trimmedArgs);
            case "hud" -> Hud.CMDExecutor(player,trimmedArgs);
            default -> player.sendMessage(CUtl.error("command"));
        }
    }
    public static ArrayList<String> CMDSuggester(DPlayer player, int pos, String[] args) {
        ArrayList<String> suggester = new ArrayList<>();
        if (pos == 1) {
            if (FileData.socialEnabled() && Helper.checkEnabled(player).destination()) suggester.add("inbox");
            if (Helper.checkEnabled(player).reload()) suggester.add("reload");
            if (Helper.checkEnabled(player).destination()) suggester.add("dest");
            if (Helper.checkEnabled(player).hud()) suggester.add("hud");
            if (Helper.checkEnabled(player).customPresets()) suggester.add("preset");
        }
        if (pos > 1) {
            String command = args[0].toLowerCase();
            // trim the start
            String[] trimmedArgs = Helper.trimStart(args, 1);
            // fix the pos
            int fixedPos = pos - 2;
            switch (command) {
                case "dest","destination" -> suggester.addAll(Destination.commandSuggester.logic(player,fixedPos+1,trimmedArgs));
                case "hud" -> suggester.addAll(Hud.CMDSuggester(player,fixedPos+1,trimmedArgs));
                case "preset" -> suggester.addAll(preset.CMDSuggester(player,fixedPos,trimmedArgs));
                case "color" -> {
                    if (fixedPos == 4) suggester.addAll(Suggester.colors(player,Suggester.getCurrent(trimmedArgs,fixedPos),true));
                }
            }
        }
        return suggester;
    }

    public static CTxT RELOAD_BUTTON = LANG.btn("reload").wrapper().color(Assets.mainColors.reload)
            .click(ClickAction.of(ClickActions.RUN_COMMAND,"/jjcoor reload"))
            .hover(HoverAction.of(new CTxT(Assets.cmdUsage.reload).color(Assets.mainColors.reload).append("\n").append(LANG.hover("reload"))));

    /**
     * reloads DirectionHUD
     * @param player null if reloading from the console
     */
    public static void reload(DPlayer player) {
        FileData.loadFiles();
        // fully reload the players
        for (DPlayer pl: Utl.getPlayers()) {
            pl.reloadDataOwned();
        }
        if (player == null) DirectionHUD.LOGGER.info(LANG.msg("reload").toString());
        else player.sendMessage(CUtl.tag().append(LANG.msg("reload").color(DColors.REFRESH)));
    }

    public static class inbox {
        public static final int PER_PAGE = 3;

        public static final Lang LANG = new Lang("dhud.inbox.");

        public static CTxT BUTTON = LANG.btn().wrapper().color(Assets.mainColors.inbox)
                .click(ClickAction.of(ClickActions.RUN_COMMAND,"/jjcoor inbox"))
                .hover(HoverAction.of(new CTxT(Assets.cmdUsage.inbox).color(Assets.mainColors.inbox).append("\n").append(LANG.hover())));

        public static void CMDExecutor(DPlayer player, String[] args) {
            if (!FileData.getConfig().getSocial().getEnabled()) return;
            // UI
            if (args.length <= 1) {
                if (args.length == 0) UI(player,1);
                else UI(player, Helper.Num.toInt(args[0]));
                return;
            }
            // DELETING
            if (args[0].equalsIgnoreCase("clear") && args.length == 2) {
                delete(player,args[1],true);
                return;
            }
            player.sendMessage(CUtl.usage(Assets.cmdUsage.inbox));
        }

        public enum Type {
            track_pending,
            track_request,
            destination
        }

        /**
         * counts down all expire clocks in the inbox
         */
        public static void tick(DPlayer player) {
            ArrayList<HashMap<String, String>> inbox = player.getPCache().getInbox();
            // don't process anything if empty
            if (inbox.isEmpty()) return;
            // iterate over the arraylist, as we are editing it, cant use for loop
            Iterator<HashMap<String, String>> iterator = inbox.iterator();
            while (iterator.hasNext()) {
                HashMap<String, String> entry = iterator.next();
                int expire = Integer.parseInt(entry.get("expire"));
                // tick the "expire" value
                entry.put("expire", String.valueOf(expire-1));
                // remove from inbox when expire is 0
                if (expire <= 0) {
                    iterator.remove();
                    // send expire messages if pending expired
                    if (entry.get("type").equals(Type.track_pending.name())) {
                        DPlayer target = new DPlayer(entry.get("player_name"));
                        if (!target.isValid()) continue;
                        target.sendMessage(CUtl.tag().append(Destination.social.track.LANG.msg("expired.target", player.getHighlightedName())));
                        player.sendMessage(CUtl.tag().append(Destination.social.track.LANG.msg("expired",target.getHighlightedName())));
                    }
                }
            }
            // save the inbox after the loop, but don't have to save the file
            player.getPCache().setInbox(inbox);
        }

        /**
         * removes all entries to deal with tracking, because tracking entries doesn't save between sessions
         */
        public static void removeAllTracking(DPlayer player) {
            // removes all pending and requests from the player and their targets
            ArrayList<HashMap<String, String>> inbox = player.getPCache().getInbox();
            // iterate over the arraylist, as we are editing it, cant use for loop
            Iterator<HashMap<String, String>> iterator = inbox.iterator();
            while (iterator.hasNext()) {
                HashMap<String, String> entry = iterator.next();
                // if pending or request, clear both from player and the target player (sync)
                if (entry.get("type").equals(Type.track_pending.name()) || entry.get("type").equals(Type.track_request.name())) {
                    // get the second type to search for in the target player (the opposite type of the player)
                    Type type = entry.get("type").equals(Type.track_pending.name())?
                            Type.track_request : Type.track_pending;
                    // use name if online mode is off
                    DPlayer target = new DPlayer(entry.get("player_uuid"));
                    if (!FileData.getConfig().getOnline()) target = new DPlayer(entry.get("player_name"));
                    if (target.isValid()) {
                        // search for the opposite type of the player and the id to match it in target inbox and remove
                        DPlayer recipient = target;
                        String id = entry.get("id");
                        recipient.runOwned(() -> removeEntry(recipient, search(recipient, type, "id", id)));
                    }
                    //remove from player
                    iterator.remove();
                }
            }
            player.getPCache().setInbox(inbox);
        }

        /**
         * searches all player entries for a matching key and value from a certain type
         * @param type null to search all types, otherwise only searches a certain type of entry
         * @param key the key to search
         * @param value the value to match
         * @return the first entry that contains the key and value
         */
        public static HashMap<String, String> search(DPlayer player, Type type, String key, String value) {
            ArrayList<HashMap<String, String>> inbox = player.getPCache().getInbox();
            for (HashMap<String, String> entry: inbox) {
                // if the type isn't null, and it doesn't match, continue to the next entry
                if (type!=null && !entry.get("type").equals(type.name())) continue;
                if (java.util.Objects.equals(entry.get(key),value)) return entry;
            }
            return null;
        }

        /**
         * gets all the entries from a certain type
         * @param type the type of entry to search for
         * @return null if none found, the list of entries if there are any
         */
        public static ArrayList<HashMap<String, String>> getAllType(DPlayer player, Type type) {
            ArrayList<HashMap<String, String>> inbox = player.getPCache().getInbox();
            ArrayList<HashMap<String, String>> matches = new ArrayList<>();
            for (HashMap<String, String> entry: inbox)
                if (entry.get("type").equals(type.name())) matches.add(0,entry);
            if (!matches.isEmpty()) return matches;
            return null;
        }

        /**
         * creates a tracking request and pending entry to both the sender and target
         * @param target the player that is going to get tracked
         * @param from the player that is sending the tracking request
         * @param time the amount of time that the entry is going to last
         */
        public static void addTracking(DPlayer target, DPlayer from, int time) {
            String ID = java.util.UUID.randomUUID().toString();
            // create the track request for the target
            HashMap<String, String> entry = new HashMap<>();
            entry.put("type", Type.track_request.toString());
            entry.put("player_name",from.getName());
            entry.put("player_uuid",from.getUUID());
            entry.put("id",ID);
            entry.put("expire", String.valueOf(time));
            HashMap<String, String> request = entry;
            target.runOwned(() -> {
                if (target.allows("track") && from.allows("track")) target.getPCache().getInbox().add(0, request);
                else from.runOwned(() -> removeEntry(from, search(from, Type.track_pending, "id", ID)));
            });
            // create the track pending for the requester
            ArrayList<HashMap<String, String>> inbox = from.getPCache().getInbox();
            entry = new HashMap<>();
            entry.put("type", Type.track_pending.toString());
            entry.put("player_name",target.getName());
            entry.put("player_uuid",target.getUUID());
            entry.put("id",ID);
            entry.put("expire", String.valueOf(time));
            inbox.add(0,entry);
            from.getPCache().setInbox(inbox);
        }

        /**
         * adds a destination to the target player's inbox
         * @param target target player
         * @param from the player who sent the destination
         * @param time how long the entry should last
         * @param dest the destination location
         */
        public static void addDest(DPlayer target, DPlayer from, int time, Dest dest) {
            if (!dest.hasXYZ() || dest.getDimension() == null) return;

            HashMap<String, String> entry = new HashMap<>();
            entry.put("type", Type.destination.name());
            entry.put("player_name",from.getName());
            entry.put("player_uuid",from.getUUID());
            entry.put("id", Helper.createID());
            entry.put("expire",String.valueOf(time));
            entry.put("dest",dest.toString());
            // add to the top of the list
            target.runOwned(() -> target.getPCache().getInbox().add(0, entry));
        }

        /**
         * removes the entry provided
         * @param entry the entry to remove
         */
        public static void removeEntry(DPlayer player, HashMap<String, String> entry) {
            if (entry == null) return;
            ArrayList<HashMap<String, String>> inbox = player.getPCache().getInbox();
            inbox.remove(entry);
            player.getPCache().setInbox(inbox);
        }

        /**
         * delete an entry via ID
         * @param ID the id of the entry to remove
         * @param playerBased if requested by the player, to send a message and return or not
         */
        public static void delete(DPlayer player, String ID, boolean playerBased) {
            Helper.ListPage<HashMap<String, String>> listPage = new Helper.ListPage<>(player.getPCache().getInbox(),PER_PAGE);
            //delete via ID (command)
            HashMap<String, String> entry = search(player,null,"id",ID);
            // stop if there's nothing to clear
            if (entry==null) return;
            // remove the entry
            removeEntry(player,entry);
            if (playerBased) {
                player.sendMessage(CUtl.tag().append(LANG.msg("cleared",new CTxT(entry.get("player_name")).color(CUtl.s()))));
                UI(player,listPage.getPageOf(entry));
            }
        }

        /**
         * makes the TxT for the entry provided
         * @param entry entry data
         * @return the TxT created
         */
        public static CTxT getEntryTxT(DPlayer player, HashMap<String, String> entry) {
            // get the entry type
            Type type = Enums.get(entry.get("type"),Type.class);
            // get the entry name
            String name = entry.get("player_name");
            // get name from UUID if online mode is on
            if (FileData.getConfig().getOnline()) {
                DPlayer player_uuid = new DPlayer(entry.get("player_uuid"));
                if (player_uuid.isValid()) name = player_uuid.getName();
            }
            // make the TxTs that make things easier
            CTxT msg = new CTxT(""),
                    time = LANG.ui("time",entry.get("expire")).color(DColors.EXTRA_INFO),
                    from = LANG.ui("from",new CTxT(name).color(CUtl.s())),
                    to = LANG.ui("to",new CTxT(name).color(CUtl.s()));
            // switch for the different type of entries
            switch (type) {
                case track_request ->
                        msg.append(LANG.ui("track_request",time).color(CUtl.p())).append(" ")
                            // to / from
                            .append("\n  ").append(from).append("\n   ")
                            // accept & deny buttons
                            .append(CUtl.LANG.btn("accept").wrapper().color(DColors.YES)
                                    .hover(HoverAction.of(CUtl.LANG.hover("accept").color(DColors.YES)))
                                    .click(ClickAction.of(ClickActions.RUN_COMMAND,"/jjcoor dest track accept-r "+name)))
                            .append(" ")
                            .append(CUtl.LANG.btn("deny").wrapper().color(DColors.NO)
                                    .hover(HoverAction.of(CUtl.LANG.hover("deny").color(DColors.NO)))
                                    .click(ClickAction.of(ClickActions.RUN_COMMAND,"/jjcoor dest track deny-r "+name)));
                case track_pending ->
                        msg.append(LANG.ui("track_pending",time).color(CUtl.p())).append(" ")
                            // to / from
                            .append("\n  ").append(to).append("\n   ")
                            // cancel button
                            .append(CUtl.LANG.btn("cancel").wrapper().color(DColors.DELETE)
                                    .hover(HoverAction.of(CUtl.LANG.hover("cancel").color(DColors.DELETE)))
                                    .click(ClickAction.of(ClickActions.RUN_COMMAND, "/jjcoor dest track cancel-r "+name)));
                case destination ->
                        msg.append(LANG.ui("destination",time).color(CUtl.p())).append(" ")
                            // x button
                            .append(new CTxT(Assets.symbols.x).wrapper().color(DColors.DELETE)
                                    .hover(HoverAction.of(LANG.hover("clear").color(DColors.DELETE)))
                                    .click(ClickAction.of(ClickActions.RUN_COMMAND,"/jjcoor inbox clear "+entry.get("id"))))
                            // to / from
                            .append("\n  ").append(from).append("\n   ")
                            // destination badge
                            .append(Destination.social.send.getSendTxt(player,new Dest(entry.get("dest"))));
            }
            return msg;
        }

        public static void UI(DPlayer player, int pg) {
            if (player.openSettings("inbox")) return;
            Helper.ListPage<HashMap<String, String>> listPage = new Helper.ListPage<>(player.getPCache().getInbox(),PER_PAGE);
            CTxT msg = new CTxT(" "), line = new CTxT("\n                                   ").strikethrough(true);
            msg.append(LANG.ui().color(Assets.mainColors.inbox)).append(line).append("\n ");
            for (HashMap<String, String> index : listPage.getPage(pg)) {
                msg.append(getEntryTxT(player,index)).append("\n ");
            }
            // no entries
            if (listPage.getList().isEmpty()) msg.append("\n ").append(LANG.ui("empty").color(DColors.DESCRIPTION).italic(true)).append("\n");
            // bottom row
            msg.append("\n ")
                    .append(listPage.getNavButtons(pg,"/jjcoor inbox ")).append(" ")
                    .append(CUtl.CButton.back("/jjcoor")).append(line);
            player.sendMessage(msg);
        }
    }

    public static class preset {
        private static final int PER_PAGE = 7;

        public static final String DEFAULT_UI_SETTINGS = "normal";

        public static final Lang LANG = new Lang("dhud.preset.");

        public static CTxT BUTTON = LANG.btn().wrapper().color(Assets.mainColors.presets)
                .click(ClickAction.of(ClickActions.RUN_COMMAND,"/jjcoor preset"))
                .hover(HoverAction.of(new CTxT("/jjcoor presets").color(Assets.mainColors.presets).append("\n").append(LANG.hover())));

        public static void colorCMDExecutor(DPlayer player, String[] args) {
            if (args.length != 5) return;
            // /jjcoor color (settings) (type) (subtype) (set/preset) (color/page)
            if (Enums.toStringList(Type.values()).contains(args[1])) {
                Type type = Type.get(args[1]);
                if (args[3].equals("set")) setColor(player,args[0],type,args[2],args[4]);
                if (args[3].equals("preset")) UI(player,args[0],type,args[2],args[4]);
            }
        }
        public static void CMDExecutor(DPlayer player, String[] args) {
            if (!Helper.checkEnabled(player).customPresets()) return;
            if (args.length <= 1) {
                // preset ui
                if (args.length == 0) custom.UI(player,1,null);
                    // via page num
                else if (Helper.Num.isNum(args[0])) custom.UI(player,Helper.Num.toInt(args[0]),null);
                    // via preset name
                else {
                    ArrayList<ColorPreset> presets = player.getPData().getColorPresets();
                    ListPage<ColorPreset> listPage = new ListPage<>(presets, PER_PAGE);
                    ArrayList<String> presetNames = custom.getNames(presets);
                    // check if the preset is valid, then get the page for that preset
                    if (presetNames.contains(args[0])) {
                        custom.UI(player, listPage.getPageOf(presets.get(presetNames.indexOf(args[0]))), null);
                    }
                }
                return;
            }
            boolean Return = false;
            // if the type has -r, remove it and enable returning
            if (args[0].contains("-r")) {
                args[0] = args[0].replace("-r","");
                Return = true;
            }
            if (args.length == 2 && args[0].equals("delete")) custom.delete(player,args[1],Return);
            if (args.length == 3) {
                if (args[0].equals("save")) custom.save(player,args[2],args[1],Return);
                if (args[0].equals("rename")) custom.rename(player,args[1],args[2],Return);
                if (args[0].equals("colorui")) custom.colorUI(player,args[2],args[1],null);
                if (args[0].equals("color")) custom.setColor(player,"",args[1],args[2],Return);
            }
        }
        public static ArrayList<String> CMDSuggester(DPlayer player, int pos, String[] args) {
            ArrayList<String> suggester = new ArrayList<>();
            if (!Helper.checkEnabled(player).customPresets()) return suggester;
            /*
               preset rename (name) (newName)
               preset save (color) (name)
               preset color (name) (color)
               preset delete (name)
             */
            if (pos == 0) {
                suggester.add("rename");
                suggester.add("save");
                suggester.add("color");
                suggester.add("delete");
                return suggester;
            }
            // if -r is attached, remove it and continue with the suggester
            if (args[0].contains("-r")) args[0] = args[0].replace("-r", "");
            if (args[0].equals("save")) {
                if (pos == 1) return Suggester.colors(player,Suggester.getCurrent(args,pos),true);
                if (pos == 2) suggester.add("name");
            } else {
                if (pos == 1) suggester.addAll(Suggester.wrapQuotes(custom.getNames(player.getPData().getColorPresets())));
                else if (args[0].equals("rename")) suggester.add("name");
                else if (args[0].equals("color")) return Suggester.colors(player,Suggester.getCurrent(args,pos),true);
            }
            return suggester;
        }

        public enum Type {
            hud,
            dest,
            saved,
            preset,
            unknown;
            public static Type get(String s) {
                try {
                    return Type.valueOf(s);
                } catch (IllegalArgumentException e) {
                    return unknown;
                }
            }
        }

        /**
         * sets color via the Type, using the setColor defined by each color type, returns to the UI
         * @param UISettings color UI settings
         * @param type color type
         * @param subtype color subtype
         * @param color the color to set
         */
        public static void setColor(DPlayer player, String UISettings, Type type, String subtype, String color) {
            // /jjcoor color (settings) (type) (subtype) set (color)
            switch (type) {
                case hud -> {
                    Hud.color.setColor(player,UISettings,subtype,color,true);
                }
                case dest -> {
                    Destination.settings.setParticleColor(player,UISettings,
                            Destination.Setting.get(subtype),color,true);
                }
                case saved -> {
                    // if using dhud set, its always local destinations
                    Destination.saved.setColor(player,new Destination.saved.DestEntry(player,subtype,false),
                            UISettings,color,true);
                }
                case preset -> {
                    custom.setColor(player,UISettings,subtype,color,true);
                }
            }
        }

        /**
         * displays the color editor with the provided settings & type
         * @param color current color to edit
         * @param UISettings color UI settings
         * @param type type of color
         * @param subtype subtype of color
         * @param stepCMD the command to change the step size
         * @return the color editor
         */
        public static CTxT colorEditor(String color, String UISettings, Type type, String subtype, String stepCMD) {
            CTxT presetsButton = new CTxT("")
                    .append(new CTxT("+").wrapper().color(DColors.ADD)
                            .click(ClickAction.of(ClickActions.SUGGEST_COMMAND,String.format("/jjcoor preset save \"%s\" ",color)))
                            .hover(HoverAction.of(LANG.hover("preset.plus",LANG.hover("preset.plus_2").color(color)))))
                    .append(LANG.btn().color(Assets.mainColors.presets).wrapper()
                            .click(ClickAction.of(ClickActions.RUN_COMMAND,String.format("/jjcoor color %s %s \"%s\" preset default",UISettings,type,subtype)))
                            .hover(HoverAction.of(LANG.hover("preset.editor",LANG.hover("preset.editor_2").color(Assets.mainColors.presets)))));

            CTxT customButton = LANG.btn("custom").wrapper().color(Assets.mainColors.custom)
                    .click(ClickAction.of(ClickActions.SUGGEST_COMMAND,String.format("/jjcoor color %s %s \"%s\" set ",UISettings,type,subtype)))
                    .hover(HoverAction.of(LANG.hover("custom",LANG.hover("custom.2").color(Assets.mainColors.custom))));

            CTxT defaultSquare = new CTxT(Assets.symbols.square).color(color).hover(HoverAction.of(CUtl.color.getBadge(color)));
            CTxT smallButton = createSizeButton(stepCMD,"small");
            CTxT normalButton = createSizeButton(stepCMD, "normal");
            CTxT bigButton = createSizeButton(stepCMD, "big");

            // initialize the change amounts for each step size
            float[] changeAmounts = new float[3];
            if (UISettings == null || UISettings.equals("normal")) {
                normalButton.color(Assets.mainColors.gray).click(null).hover(null);
                changeAmounts[0] = 0.02f;
                changeAmounts[1] = 0.05f;
                changeAmounts[2] = 0.1f;
            } else if (UISettings.equals("small")) {
                smallButton.color(Assets.mainColors.gray).click(null).hover(null);
                changeAmounts[0] = 0.005f;
                changeAmounts[1] = 0.0125f;
                changeAmounts[2] = 0.025f;
            } else if (UISettings.equals("big")) {
                bigButton.color(Assets.mainColors.gray).click(null).hover(null);
                changeAmounts[0] = 0.04f;
                changeAmounts[1] = 0.1f;
                changeAmounts[2] = 0.2f;
            }
            ArrayList<CTxT> hsbList = new ArrayList<>();
            for (int i = 0; i < 3; i++) {
                hsbList.add(new CTxT("-").wrapper());
                hsbList.add(new CTxT("+").wrapper());
            }
            int i = 0;
            // todo color editor logic, dissect later i was dumb and didn't comment whyy...
            for (int changeAmt = 0; changeAmt < 3;changeAmt++) {
                for (int plus = i;plus < i+2;plus++) {
                    String editedColor = CUtl.color.editHSB(changeAmt,color,(plus%2==0)?changeAmounts[changeAmt]*-1:(changeAmounts[changeAmt]));
                    hsbList.get(plus).color(editedColor.equals(color)?Assets.mainColors.gray:editedColor);
                    if (!editedColor.equals(color)) {
                        hsbList.get(plus).hover(HoverAction.of(LANG.get("color.hover.set",CUtl.color.getBadge(editedColor))));
                        hsbList.get(plus).click(ClickAction.of(ClickActions.RUN_COMMAND,String.format("/jjcoor color %s %s \"%s\" set \"%s\"",UISettings,type,subtype,editedColor)));
                    }
                }
                i = i+2;
            }

            return new CTxT(" ")
                    .append(presetsButton).append(" ").append(customButton).append("\n\n")
                    .append("  ")
                    .append(hsbList.get(0)).append(" ").append(defaultSquare).append(" ").append(hsbList.get(1)).append(" ").append(LANG.get("editor.hue")).append("\n  ")
                    .append(hsbList.get(2)).append(" ").append(defaultSquare).append(" ").append(hsbList.get(3)).append(" ").append(LANG.get("editor.saturation")).append("\n  ")
                    .append(hsbList.get(4)).append(" ").append(defaultSquare).append(" ").append(hsbList.get(5)).append(" ").append(LANG.get("editor.brightness")).append("\n\n ")
                    .append(smallButton).append(" ").append(normalButton).append(" ").append(bigButton);
        }

        /**
         * creates the sizing button for the color editor - as the code for each button is identical
         * @param stepCMD
         * @param size
         * @return
         */
        private static CTxT createSizeButton(String stepCMD, String size) {
            CTxT buttonTxT = LANG.get("editor.step.button."+size).color(CUtl.s());
            return new CTxT(buttonTxT).click(ClickAction.of(ClickActions.RUN_COMMAND,String.format(stepCMD,size)))
                    .hover(HoverAction.of(LANG.get("editor.step.hover",buttonTxT))).wrapper();
        }

        /**
         * the presets UI
         * @param UISettings color UI settings
         * @param type type of color
         * @param subtype subtype of color
         * @param page the page to display
         */
        public static void UI(DPlayer player, String UISettings, Type type, String subtype, String page) {
            if (player.openSettings("preset")) return;
            // top button initialization
            String clickCMD = String.format("/jjcoor color %s %s \"%s\" ",UISettings,type,subtype);

            CTxT defaultBtn = LANG.btn("default").color(CUtl.s()).click(ClickAction.of(ClickActions.RUN_COMMAND,clickCMD+"preset default")).wrapper(),
                    minecraftBtn = LANG.btn("minecraft").color(CUtl.s()).click(ClickAction.of(ClickActions.RUN_COMMAND,clickCMD+"preset minecraft")).wrapper(),
                    customBtn = new CTxT(" ").append(LANG.btn("custom").color(CUtl.s()).click(ClickAction.of(ClickActions.RUN_COMMAND,clickCMD+"preset custom")).wrapper()), // space at start for alignment
                    list = new CTxT(""); // text for inside the UI

            // code for the button selector page, default and mc colors
            if (page.equals("default") || page.equals("minecraft")) {
                List<String> colorStrings, colors;
                int rowAmt;
                if (page.equals("default")) {
                    // disable the current page button & set the data for the loop
                    defaultBtn.color(Assets.mainColors.gray).click(null).hover(null);
                    colorStrings = List.of("red","orange","yellow","green","blue","purple","gray");
                    colors = CUtl.color.DEFAULT_COLORS;
                    rowAmt = 3;
                } else {
                    minecraftBtn.color(Assets.mainColors.gray).click(null).hover(null);
                    colorStrings = List.of("red","yellow","green","aqua","blue","purple","gray");
                    colors = List.of("#FF5555","#AA0000",
                            "#FFFF55","#FFAA00",
                            "#55FF55","#00AA00",
                            "#55FFFF","#00AAAA",
                            "#5555FF","#0000AA",
                            "#FF55FF","#AA00AA",
                            "#AAAAAA","#555555");
                    rowAmt = 2;
                }
                int colorIndex = 0;
                // for all the preset color types
                for (String s : colorStrings) {
                    list.append("\n ");
                    // for x amt of colors per type
                    for (int i = 0; i < rowAmt;i++) {
                        String color = colors.get(colorIndex);
                        list.append(new CTxT(Assets.symbols.square).wrapper().color(color)
                                .click(ClickAction.of(ClickActions.RUN_COMMAND,String.format(clickCMD+"set \"%s\"",color)))
                                .hover(HoverAction.of(LANG.get("color.hover.set", CUtl.color.getBadge(color)))));
                        colorIndex++;
                    }
                    list.append(" ").append(LANG.get("color."+s));
                }
            } else {
                // custom, just numbers for the pages instead of an identifier, easier that way trust me
                int pg = Helper.Num.toInt(page);
                ListPage<ColorPreset> listPage = new ListPage<>(player.getPData().getColorPresets(),7);
                customBtn = listPage.getNavButtons(pg,clickCMD+"preset ");
                for (ColorPreset preset : listPage.getPage(pg)) {
                    String color = preset.color(), name = preset.name();
                    list.append("\n ").append(new CTxT(Assets.symbols.square).color(color).wrapper()
                                    .click(ClickAction.of(ClickActions.RUN_COMMAND,String.format(clickCMD+"set \"%s\"",color)))
                                    .hover(HoverAction.of(LANG.get("color.hover.set",CUtl.color.getBadge(color)))))
                            .append(" ").append(new CTxT(name).color(color));
                }
                // fill in the gaps if entries don't fill whole page (consistency)
                if (listPage.getPage(pg).size() != PER_PAGE) {
                    for (int i = listPage.getPage(pg).size(); i < PER_PAGE; i++)
                        list.append("\n   ");
                }
            }
            // get the correct back button
            String backCMD = switch (type) {
                case hud -> "/jjcoor hud color "+subtype+" edit "+UISettings;
                case dest -> "/jjcoor dest settings colorui "+subtype+" "+UISettings;
                case saved -> "/jjcoor dest saved edit colorui \""+subtype+"\" "+UISettings;
                case preset -> "/jjcoor preset colorui \""+subtype+"\" "+UISettings;
                default -> "/jjcoor";
            };
            // final building of the message
            CTxT msg = new CTxT(" ").append(LANG.ui().color(Assets.mainColors.presets))
                    .append(new CTxT("\n                               \n").strikethrough(true))
                    .append(" ").append(defaultBtn).append(" ").append(minecraftBtn).append("\n").append(list)
                    .append("\n\n   ").append(customBtn).append("  ").append(CUtl.CButton.back(backCMD))
                    .append(new CTxT("\n                               ").strikethrough(true));
            player.sendMessage(msg);
        }

        /**
         * everything for the custom color presets
         */
        public static class custom {

            /**
             * update from the old preset system to the new one (1.7)
             * <p>
             * - adds names to each preset entry
             * @param oldList the old list to update
             * @return the updated list
             */
            public static ArrayList<String> updateTo1_7(ArrayList<String> oldList) {
                ArrayList<String> list = new ArrayList<>();
                if (oldList.size() < 14) return list; // broken list return empty
                for (byte i = 0; i < 14; i++) {
                    String old = oldList.get(i);
                    if (!old.equals("#ffffff")) list.add((i+1)+"|"+old);
                }
                return list;
            }

            /**
             * validate the config entry, making sure it works without throwing errors & updates to the 2.0 record preset system
             * @param list the current preset list
             * @return the updated list
             */
            public static ArrayList<ColorPreset> updateTo2_0(ArrayList<String> list) {
                ArrayList<ColorPreset> output = new ArrayList<>();
                for (String preset: list) {
                    // if not formatted properly, remove
                    if (!preset.contains("|#")) continue;
                    String name = preset.substring(0, preset.lastIndexOf("|#"));
                    String color = preset.substring(preset.lastIndexOf("|#")+1);

                    // if name too long, remove
                    if (name.length() > Helper.MAX_NAME) continue;

                    // if color is invalid, remove
                    if (!color.equals("#ffffff") && CUtl.color.format(color).equals("#ffffff")) continue;
                    output.add(new ColorPreset(name, color));
                }
                return output;
            }

            /**
             * gets the color badge of the preset
             * @param preset the preset to make the badge
             * @param square if there should be a square with the color or not
             * @return the badge
             */
            public static CTxT getBadge(ColorPreset preset, boolean square) {
                return new CTxT((square?Assets.symbols.square+" ":"")+preset.name()).color(preset.color());
            }

            /**
             * gets the list of all preset names
             * @param presets the list with all presets
             * @return the list of all preset names
             */
            public static ArrayList<String> getNames(ArrayList<ColorPreset> presets) {
                return presets.stream().map(ColorPreset::name).collect(Collectors.toCollection(ArrayList::new));
            }

            /**
             * gets the list of all preset colors
             * @param presets the list with all presets
             * @return the list of all preset colors
             */
            public static ArrayList<String> getColors(ArrayList<ColorPreset> presets) {
                return presets.stream().map(ColorPreset::color).collect(Collectors.toCollection(ArrayList::new));
            }

            /**
             * the custom presets UI
             * @param pg the page of the custom presets to display
             * @param aboveTxT the TxT to show above the UI
             */
            public static void UI(DPlayer player, int pg, CTxT aboveTxT) {
                if (player.openSettings("preset")) return;
                CTxT msg = aboveTxT==null?new CTxT(" "):aboveTxT.append("\n "),
                        line = new CTxT("\n                               ").strikethrough(true);
                msg.append(LANG.ui("custom").color(Assets.mainColors.presets)).append(line);

                CTxT addBtn = new CTxT("+").wrapper().color(DColors.ADD)
                        .click(ClickAction.of(ClickActions.SUGGEST_COMMAND,"/jjcoor preset save-r "))
                        .hover(HoverAction.of(LANG.hover("save").color(DColors.ADD)));
                // disable if max saved colors reached
                if (player.getPData().getColorPresets().size() >= FileData.getConfig().getMaxColorPresets())
                    addBtn.color(DColors.DISABLED).click(null).hover(null);

                ListPage<ColorPreset> listPage = new ListPage<>(player.getPData().getColorPresets(),PER_PAGE);

                for (ColorPreset preset : listPage.getPage(pg)) {
                    String color = preset.color(), name = preset.name();
                    msg.append("\n ")
                            // X BUTTON
                            .append(new CTxT(Assets.symbols.x).color(DColors.DELETE).wrapper()
                                    .click(ClickAction.of(ClickActions.RUN_COMMAND,String.format("/jjcoor preset delete-r \"%s\"",name)))
                                    .hover(HoverAction.of(LANG.hover("delete",getBadge(preset,true)).color(DColors.DELETE))))
                            .append(" ")
                            // COLOR
                            .append(new CTxT(Assets.symbols.square).color(color).wrapper()
                                    .click(ClickAction.of(ClickActions.RUN_COMMAND,String.format("/jjcoor preset colorui \"%s\" normal",name)))
                                    .hover(HoverAction.of(LANG.hover("color",CUtl.color.getBadge(color)))))
                            // NAME
                            .append(new CTxT(name).color(color).wrapper()
                                    .click(ClickAction.of(ClickActions.SUGGEST_COMMAND,String.format("/jjcoor preset rename-r \"%s\" ",name)))
                                    .hover(HoverAction.of(LANG.hover("rename",getBadge(preset,false)))));
                }

                // fill in the gaps if entries don't fill whole page (consistency)
                if (listPage.getPage(pg).size() != PER_PAGE) {
                    for (int i = listPage.getPage(pg).size(); i < PER_PAGE; i++)
                        msg.append("\n");
                }
                msg.append("\n\n ")
                        .append(addBtn).append(" ")
                        .append(listPage.getNavButtons(pg,"/jjcoor preset "))
                        .append(" ").append(CUtl.CButton.back("/jjcoor"))
                        .append(line);
                player.sendMessage(msg);
            }

            /**
             * the UI for changing a preset color
             * @param UISettings the ui settings
             * @param name the name of the preset to edit
             * @param aboveTxT the TxT above the UI
             */
            public static void colorUI(DPlayer player, String UISettings, String name, CTxT aboveTxT) {
                if (player.openSettings("preset")) return;
                ArrayList<ColorPreset> presets = player.getPData().getColorPresets();
                ArrayList<String> names = getNames(presets);
                if (!names.contains(name)) return;
                String currentColor = getColors(presets).get(names.indexOf(name));
                CTxT line = new CTxT("\n                               ").strikethrough(true);
                CTxT msg = new CTxT("");
                if (aboveTxT != null) msg.append(aboveTxT).append("\n");

                msg.append(" ").append(LANG.ui("color").color(currentColor))
                        .append(line).append("\n")
                        .append(preset.colorEditor(currentColor,UISettings,Type.preset,name,"/jjcoor preset colorui \""+name+"\" %s"))
                        .append("\n\n           ").append(CUtl.CButton.back(String.format("/jjcoor preset \"%s\"",name))).append(line);
                player.sendMessage(msg);
            }

            /**
             * sets the color of the selected preset
             * @param UISettings the ui settings
             * @param name the name of the preset
             * @param color the new color to set to
             * @param Return whether to return to the UI or not
             */
            public static void setColor(DPlayer player, String UISettings, String name, String color, boolean Return) {
                ArrayList<ColorPreset> presets = player.getPData().getColorPresets();
                ArrayList<String> names = getNames(presets);
                // remove the bad data
                if (!names.contains(name)) {
                    player.sendMessage(preset.LANG.err("invalid"));
                    return;
                }
                // color fixer
                color = CUtl.color.colorHandler(player,color);
                // find the pos of the current preset and replace with the new color
                int index = names.indexOf(name);
                ColorPreset oldPreset = presets.get(index), preset = new ColorPreset(name,color);
                presets.set(index,preset);
                player.getPData().setColorPresets(presets);
                if (Return) colorUI(player,UISettings,name,null);
                else player.sendMessage(CUtl.tag().append(LANG.msg("color",getBadge(oldPreset,false),CUtl.color.getBadge(color))));
            }

            /**
             * saves a new preset
             * @param Return displays the UI or not
             */
            public static void save(DPlayer player, String name, String color, boolean Return) {
                ArrayList<ColorPreset> presets = player.getPData().getColorPresets();
                // errors
                if (getNames(presets).contains(name)) {
                    player.sendMessage(LANG.err("duplicate"));
                    return;
                }
                if (name.length() > Helper.MAX_NAME) {
                    player.sendMessage(CUtl.LANG.err("length",Helper.MAX_NAME));
                    return;
                }
                if (presets.size() >= FileData.getConfig().getMaxColorPresets()) {
                    player.sendMessage(LANG.err("max"));
                    return;
                }
                // fix the color
                color = CUtl.color.colorHandler(player,color);
                // add & save the preset
                ColorPreset entry = new ColorPreset(name,color);
                presets.add(entry);
                player.getPData().setColorPresets(presets);
                // listPage for getting the page of the new entry when returning
                ListPage<ColorPreset> listPage = new ListPage<>(presets,PER_PAGE);
                CTxT msg = CUtl.tag().append(LANG.msg("save",getBadge(entry,true)));
                if (Return) UI(player,listPage.getPageOf(presets.get(presets.size()-1)),msg);
                else player.sendMessage(msg);
            }

            /**
             * renames an existing preset
             * @param Return displays the UI or not
             */
            public static void rename(DPlayer player, String name, String newName, boolean Return) {
                ArrayList<ColorPreset> presets = player.getPData().getColorPresets();
                ArrayList<String> names = getNames(presets);
                // remove the bad data
                if (!names.contains(name)) {
                    player.sendMessage(LANG.err("invalid"));
                    return;
                }
                if (names.contains(newName)) {
                    player.sendMessage(LANG.err("duplicate"));
                    return;
                }
                if (newName.length() > Helper.MAX_NAME) {
                    player.sendMessage(CUtl.LANG.err("length",Helper.MAX_NAME));
                    return;
                }
                int index = names.indexOf(name);
                ColorPreset oldEntry = presets.get(index), newEntry = new ColorPreset(newName,oldEntry.color());
                presets.set(index,newEntry);
                player.getPData().setColorPresets(presets);
                // player formatting
                CTxT msg = CUtl.tag().append(LANG.msg("rename",getBadge(oldEntry,false),getBadge(newEntry,false)));
                ListPage<String> listPage = new ListPage<>(names,PER_PAGE);
                if (Return) UI(player,listPage.getPageOf(name),msg);
                else player.sendMessage(msg);
            }

            /**
             * deletes an existing preset
             * @param Return displays the UI or not
             */
            public static void delete(DPlayer player, String name, boolean Return) {
                ArrayList<ColorPreset> presets = player.getPData().getColorPresets();
                ArrayList<String> names = getNames(presets);
                // remove the bad data
                if (!names.contains(name)) {
                    player.sendMessage(LANG.err("invalid"));
                    return;
                }
                ColorPreset entry = presets.get(names.indexOf(name));
                // remove the preset
                presets.remove(entry);
                player.getPData().setColorPresets(presets);
                // player formatting
                CTxT msg = CUtl.tag().append(LANG.msg("delete",getBadge(entry,true)));
                ListPage<String> listPage = new ListPage<>(names,PER_PAGE);
                if (Return) UI(player,listPage.getPageOf(name),msg);
                else player.sendMessage(msg);
            }
        }
    }

    /**
     * the main directionHUD UI
     */
    public static void UI(DPlayer player) {
        if (player.openSettings("settings")) return;
        CTxT msg = new CTxT(" "), line = new CTxT("\n                             ").strikethrough(true);
        msg.append(new CTxT("啾啾坐标").color(CUtl.p())
                        .hover(HoverAction.of(new CTxT(DirectionHUD.getData().getVersion()+Assets.symbols.link).color(CUtl.s())))
                        .click(ClickAction.of(ClickActions.OPEN_URL,"https://modrinth.com/mod/directionhud/changelog")))
                .append(line).append("\n ");
        // hud
        if (Helper.checkEnabled(player).hud()) msg.append(Hud.BUTTON).append("  ");
        // dest
        if (Helper.checkEnabled(player).destination()) msg.append(Destination.BUTTON);
        msg.append("\n\n ");
        // presets
        if (Helper.checkEnabled(player).customPresets()) msg.append(preset.BUTTON).append(" ");
        // inbox
        if (FileData.getConfig().getSocial().getEnabled()) msg.append(inbox.BUTTON);
        // reload (if enabled)
        if (Helper.checkEnabled(player).reload()) msg.append("\n\n ").append(RELOAD_BUTTON);
        msg.append(line);
        player.sendMessage(msg);
    }
}
