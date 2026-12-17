package one.oth3r.directionhud.common;

import one.oth3r.directionhud.common.assets.DColors;
import one.oth3r.directionhud.common.files.FileData;
import one.oth3r.directionhud.common.files.GlobalDest;
import one.oth3r.directionhud.common.files.dimension.Dimension;
import one.oth3r.directionhud.common.files.playerdata.PlayerData;
import one.oth3r.directionhud.common.utils.*;
import one.oth3r.directionhud.common.utils.Helper.Command.Suggester;
import one.oth3r.directionhud.common.utils.Helper.Num;
import one.oth3r.directionhud.common.utils.Helper.ListPage;
import one.oth3r.directionhud.common.utils.Helper.Enums;
import one.oth3r.directionhud.utils.DPlayer;
import one.oth3r.directionhud.utils.Utl;
import one.oth3r.directionhud.common.Destination.Setting.*;
import one.oth3r.directionhud.utils.CTxT;
import one.oth3r.otterlib.chat.click.ClickAction;
import one.oth3r.otterlib.chat.click.ClickActions;
import one.oth3r.otterlib.chat.hover.HoverAction;

import java.util.*;
import java.util.stream.Collectors;

public class Destination {
    public enum Setting {
        autoclear,
        autoclear_rad,
        autoconvert,
        ylevel,
        particles__dest,
        particles__dest_color,
        particles__line,
        particles__line_color,
        particles__tracking,
        particles__tracking_color,
        features__send,
        features__track,
        features__track_request_mode,
        features__lastdeath,
        none;
        @Override
        public String toString() {
            return name().replace("__",".");
        }
        // . = _ and _ == __
        public static Setting get(String s) {
            try {
                return Setting.valueOf(s.replace(".","__"));

            } catch (IllegalArgumentException e) {
                return none;
            }
        }
        public static ArrayList<Setting> colors() {
            return new ArrayList<>(Arrays.asList(particles__dest_color, particles__line_color, particles__tracking_color));
        }
        public static ArrayList<Setting> base() {
            ArrayList<Setting> list = new ArrayList<>(Arrays.asList(values()));
            list.remove(features__track_request_mode);
            list.remove(autoclear_rad);
            list.remove(none);
            list.removeAll(colors());
            return list;
        }
        public static ArrayList<Setting> bool() {
            return base();
        }
        public static ArrayList<Setting> dest() {
            ArrayList<Setting> list = new ArrayList<>();
            list.add(autoclear);
            list.add(autoconvert);
            list.add(ylevel);
            return list;
        }
        public static ArrayList<Setting> particles() {
            ArrayList<Setting> list = new ArrayList<>();
            list.add(particles__line);
            list.add(particles__dest);
            list.add(particles__tracking);
            return list;
        }
        public static ArrayList<Setting> features() {
            ArrayList<Setting> list = new ArrayList<>();
            list.add(features__track);
            list.add(features__send);
            list.add(features__lastdeath);
            return list;
        }
        public enum TrackingRequestMode {
            request,
            instant;
            public String getSymbol() {
                if (this.equals(request)) return Assets.symbols.envelope;
                else return Assets.symbols.lighting_bolt;
            }
        }
    }
    public static class commandExecutor {

        public static void logic(DPlayer player, String[] args) {
            if (!Helper.checkEnabled(player).destination()) return;
            if (args.length == 0) {
                UI(player);
                return;
            }

            String type = args[0].toLowerCase();
            String[] trimmedArgs = Helper.trimStart(args, 1);

            switch (type) {
                case "set" -> dest.setCMDExecutor(player, trimmedArgs);
                case "clear" -> dest.clear(player, 1);
                case "saved" -> saved.CMDExecutor(player, trimmedArgs);
                case "add" -> saved.addCMDExecutor(player, trimmedArgs, false);
                case "global" -> saved.globalCMDExecutor(player,trimmedArgs);
                case "lastdeath" -> lastdeath.CMDExecutor(player, trimmedArgs);
                case "settings" -> settings.CMDExecutor(player, trimmedArgs);
                case "send" -> social.send.CMDExecutor(player, trimmedArgs);
                case "track" -> social.track.CMDExecutor(player, trimmedArgs);
                default -> player.sendMessage(CUtl.error("command"));
            }
        }

    }
    public static class commandSuggester {
        public static ArrayList<String> logic(DPlayer player, int pos, String[] args) {
            ArrayList<String> suggester = new ArrayList<>();
            if (!Helper.checkEnabled(player).destination()) return suggester;
            if (pos == 1) {
                pos = 0;
                if (Helper.checkEnabled(player).lastdeath()) suggester.add("lastdeath");
                if (Helper.checkEnabled(player).saving()) {
                    suggester.add("add");
                    suggester.add("saved");
                }
                if (Helper.checkEnabled(player).global()){
                    suggester.add("global");
                }
                suggester.add("set");
                if (dest.get(player).hasXYZ()) suggester.add("clear");
                suggester.add("settings");
                if (Helper.checkEnabled(player).send()) suggester.add("send");
                if (Helper.checkEnabled(player).track()) suggester.add("track");
            }
            if (pos > 1) {
                String command = args[0].toLowerCase();
                args = Helper.trimStart(args, 1);
                pos = pos - 2;
                switch (command) {
                    case "saved" -> suggester.addAll(saved.CMDSuggester(player,pos,args));
                    case "add" -> suggester.addAll(saved.addCMDSuggester(player,pos,args));
                    case "global" -> suggester.addAll(saved.globalCMDSuggester(player,pos,args));
                    case "settings" -> suggester.addAll(settings.CMDSuggester(player, pos,args));
                    case "color" -> {
                        if (pos == 3 && args[0].equals("set")) suggester.addAll(Suggester.colors(player,Suggester.getCurrent(args,pos),true));
                    }
                    case "set" -> suggester.addAll(dest.setCMDSuggester(player,pos,args));
                    case "send" -> suggester.addAll(social.send.CMDSuggester(player,pos,args));
                    case "track" -> suggester.addAll(social.track.CMDSuggester(player,pos,args));
                }
            }
            String current = Suggester.getCurrent(args,pos);

            return Suggester.filter(suggester,current);
        }
    }

    public static final Lang LANG = new Lang("destination.");

    public static class dest {
        public static CTxT SET_BUTTON() {
            return LANG.btn("set").wrapper().color(Assets.mainColors.set)
                    .click(ClickAction.of(ClickActions.SUGGEST_COMMAND,"/jjcoor dest set "))
                    .hover(HoverAction.of(new CTxT(Assets.cmdUsage.destSet).color(Assets.mainColors.set)
                            .append("\n").append(LANG.hover("set_self"))));
        }
        public static CTxT CLEAR_BUTTON(DPlayer player) {
            boolean o = Destination.dest.get(player).hasXYZ();
            String clearColor = o ? DColors.DELETE : DColors.DISABLED;
            return new CTxT(Assets.symbols.x).wrapper().color(clearColor)
                    .click(ClickAction.of(o?1:0,"/jjcoor dest clear"))
                    .hover(HoverAction.of(new CTxT(Assets.cmdUsage.destClear).color(clearColor)
                            .append("\n").append(LANG.hover("clear"))));
        }
        public static Dest get(DPlayer player) {
            // get from cache because called in a loop
            Dest dest = player.getPCache().getDEST().getDestination();
            if (!dest.hasXYZ()) return new Dest();
            if (player.getPCache().getDEST().getDestSettings().getYlevel()) dest.setY(player.getVec().getBlockY());
            return new Dest(dest);
        }
        public static boolean inAutoClearRadius(DPlayer player, Loc loc) {
            if (loc.getDimension() != null && !loc.getDimension().equals(player.getDimension())) return false;
            if ((boolean) player.getPData().getDEST().getSetting(Setting.autoclear))
                return player.getVec().distanceTo(loc.getVec(player)) <= (int) player.getPData().getDEST().getSetting(Setting.autoclear_rad);
            else return false;
        }

        /**
         * gets the distance to the destination. <br>
         * @return the distance, -1 if there's no destination set
         */
        public static int getDist(DPlayer player) {
            Dest dest = get(player);

            if (!dest.hasXYZ()) return -1;
            return (int) player.getVec().distanceTo(get(player).getVec(player));
        }

        /**
         * clears the destination without notifying the player
         */
        public static void clear(DPlayer player) {
            player.getPData().getDEST().setDest(new Dest());
        }
        /**
         * clears the destination with a message for the player
         * @param reason the reason for clearing
         *               1 = command based, player did it
         *               2 = reaching the destination
         *               3 = switching dimensions
         */
        public static void clear(DPlayer player, int reason) {
            // if the destination was already cleared
            if (!get(player).hasXYZ()) {
                player.sendMessage(LANG.err("cleared"));
                return;
            }
            Dest current = get(player);
            // get the reason for clearing
            CTxT reasonTxT = LANG.msg("cleared." + switch (reason) {
                case 2 -> "reached";
                case 3 -> "dimension";
                default -> "command";
            }).append(" ");
            // add the set buttons
            reasonTxT.append(setButtons(current,
                    // only convert if reason is switching & convertible
                    reason == 3 && Dimension.canConvert(player.getDimension(),current.getDimension())
            ));
            // clear the destination
            clear(player);
            // send the message
            player.sendMessage(CUtl.tag().append(LANG.msg("cleared", reasonTxT.color(DColors.EXTRA_INFO))));
        }
        /**
         * sets the destination without notifying the player, still checks for autoclear instantly clearing or not
         */
        public static void set(DPlayer player, Dest loc) {
            if (!inAutoClearRadius(player, loc)) {
                player.getPData().getDEST().setDest(loc);
            }
        }
        /**
         * generates the set message for the player
         * @param setLoc the text for the location set
         */
        public static void setMSG(DPlayer player, CTxT setLoc) {
            player.sendMessage(CUtl.tag().append(LANG.msg("set",setLoc)).append("\n ")
                    .append(LANG.msg("set.info",
                            CUtl.toggleTxT((boolean) player.getPData().getDEST().getSetting(Setting.autoclear)),
                            CUtl.toggleTxT((boolean) player.getPData().getDEST().getSetting(Setting.autoconvert))).color(DColors.EXTRA_INFO).italic(true)));
        }
        /**
         * sets the destination with bad data checks and convert toggle
         * @param dest the location to set
         * @param convert to convert to the players dimension or not
         */
        public static void playerSet(DPlayer player, Dest dest, boolean convert) {
            trySet(player, dest, convert);
        }

        /** Report whether navigation actually started, for menu and command feedback. */
        public static boolean trySet(DPlayer player, Dest dest, boolean convert) {
            // handle bad data
            if (!dest.hasXYZ()) {
                player.sendMessage(CUtl.error("coordinates"));
                return false;
            }
            if (dest.getDimension() == null) {
                player.sendMessage(CUtl.error("dimension"));
                return false;
            }

            CTxT convertTag = new CTxT("");
            if (convert && Dimension.canConvert(player.getDimension(),dest.getDimension())) {
                // fill the convert tag
                convertTag.append(" ").append(LANG.msg("set.converted").color(DColors.EXTRA_INFO).italic().hover(HoverAction.of(dest.getBadge())));
                // convert the loc
                dest.convertTo(player.getDimension());
            }
            // check if already in autoclear radius
            if (inAutoClearRadius(player,dest)) {
                player.sendMessage(LANG.err("already_at"));
                return false;
            }
            // set the destination and send the message
            set(player, dest);
            setMSG(player,dest.getBadge().append(convertTag));
            return true;
        }

        /**
         * sets the destination to a saved destination
         * @param global if it's a global destination
         * @param name the name of the destination to get
         * @param convert to convert to the players destination or not
         */
        public static void setSaved(DPlayer player, String name, boolean global, boolean convert) {
            saved.DestEntry destination = new saved.DestEntry(player,name,global);
            // handle bad data
            if (!destination.hasDestRequirements()) {
                player.sendMessage(CUtl.error("dest.invalid"));
                return;
            }
            CTxT convertTag = new CTxT("");
            if (convert && Dimension.canConvert(player.getDimension(),destination.getDimension())) {
                // fill the convert tag
                convertTag.append(" ").append(LANG.msg("set.converted").color(DColors.EXTRA_INFO).italic().hover(HoverAction.of(destination.getBadge())));
                // convert the loc
                destination.convertTo(player.getDimension());
            }
            // check if already in autoclear radius (after converting)
            if (inAutoClearRadius(player,destination)) {
                player.sendMessage(LANG.err("already_at"));
                return;
            }
            set(player,destination.getThis());
            setMSG(player,destination.getBadge().append(convertTag));
        }

        /**
         * creates the set buttons for the destination
         * @param destination the command to set the destination
         * @param convert if the convert button should be there too
         * @return the set buttons
         */
        public static CTxT setButtons(Dest destination, boolean convert) {
            CTxT out = new CTxT("");
            if (!destination.isValid()) return out;

            // get the set command
            String setCMD = "/jjcoor dest set " + destination.toCMD();

            out.append(LANG.btn("set").wrapper().color(Assets.mainColors.set)
                    .click(ClickAction.of(ClickActions.RUN_COMMAND,setCMD))
                    .hover(HoverAction.of(LANG.btn("set").color(Assets.mainColors.set).append("\n").append(LANG.hover("set")))));

            // make the convert button if needed
            if (convert) {
                out.append(" ").append(new CTxT(Assets.symbols.convert).wrapper().color(Assets.mainColors.convert)
                        .click(ClickAction.of(ClickActions.RUN_COMMAND, setCMD + " convert"))
                        .hover(HoverAction.of(LANG.btn("convert").color(Assets.mainColors.convert).append("\n").append(LANG.hover("convert")))));
            }

            return out;
        }

        /**
         * gets a destination from command args
         * @param args the destination args ONLY (trim out excess beforehand)
         * @return the destination from the args
         */
        public static Dest getDestArgs(DPlayer player, String[] args, boolean reqName) {
            if (args.length == 0) return new Dest();
            // <xyz or xy> (dimension) (color)
            // (name) <xyz or xy> (dimension) (color)

            // (name) <x> (y) <z> (dimension) (color)

            String pDIM = player.getDimension();

            // make sure NAME only entries if reqName is true
            if (args.length > 1 && Num.isNum(args[0]) && reqName) return new Dest();

            // a boolean for checking if they are using a name alongside the coords, and is able to continue suggesting
            boolean isNameContinue = false;
            // pos < 2, only the name would be present
            if (args.length <= 2) isNameContinue = !Num.isNum(args[0]);
            // pos > 2, the name & maybe a color is preset, so check for that
            if (args.length > 2) isNameContinue = (!Num.isNum(args[0]) && Num.isNum(args[1]));

            // NAME
            if (args.length == 1) {
                // just the name
                if (isNameContinue) {
                    return new Dest(player,args[0],null);
                }
            }

            // x z OR NAME (COLOR)
            if (args.length == 2) {
                // name and color
                if (isNameContinue) {
                    return new Dest(player,args[0],args[1]);
                }
                // x and z
                return new Dest(Num.toInt(args[0]),null,Num.toInt(args[1]),pDIM,null,null);
            }

            // NAME x z OR x y (z, DIM)
            if (args.length == 3) {
                // name
                if (isNameContinue) {
                    return new Dest(Num.toInt(args[1]), null, Num.toInt(args[2]), pDIM, args[0], null);
                }

                // NO NAME
                // if DIM
                if (Dimension.getAllIDs().contains(args[2])) {
                    return new Dest(Num.toInt(args[0]),null,Num.toInt(args[1]),args[2],null,null);
                }
                // Z
                return new Dest(Num.toInt(args[0]),Num.toInt(args[1]),Num.toInt(args[2]),pDIM,null,null);
            }

            // NAME x y (z, color, DIM) OR x y z (DIM)
            if (args.length == 4) {
                // name
                if (isNameContinue) {
                    // if DIM
                    if (Dimension.getAllIDs().contains(args[3])) {
                        return new Dest(Num.toInt(args[1]),null,Num.toInt(args[2]),args[3],args[0],null);
                    }
                    // if color (not num)
                    if (!Num.isNum(args[3])) {
                        return new Dest(Num.toInt(args[1]),null,Num.toInt(args[2]),pDIM,args[0],CUtl.color.colorHandler(player,args[3]));
                    }
                    // z
                    return new Dest(Num.toInt(args[1]),Num.toInt(args[2]),Num.toInt(args[3]),pDIM,args[0],null);
                }

                // NO NAME
                // if DIM
                if (Dimension.getAllIDs().contains(args[3])) {
                    return new Dest(Num.toInt(args[0]),Num.toInt(args[1]),Num.toInt(args[2]),args[3],null,null);
                }
                // else IGNORE (don't do color on no name destinations)
                return new Dest(Num.toInt(args[0]),Num.toInt(args[1]),Num.toInt(args[2]),pDIM,null,null);
            }

            // NAME x y z (DIM, color) OR NAME x z (DIM) (color)
            if (args.length == 5) {
                // if NAME (not num)
                if (isNameContinue) {
                    // if there's (z)
                    if (Num.isNum(args[3])) {
                        // if DIM
                        if (Dimension.getAllIDs().contains(args[4])) {
                            return new Dest(Num.toInt(args[1]),Num.toInt(args[2]),Num.toInt(args[3]),args[4],args[0],null);
                        }
                        // else color
                        return new Dest(Num.toInt(args[1]),Num.toInt(args[2]),Num.toInt(args[3]),pDIM,args[0],CUtl.color.colorHandler(player,args[4]));
                    }

                    // if no Z
                    return new Dest(Num.toInt(args[1]),null,Num.toInt(args[2]),args[3],args[0],CUtl.color.colorHandler(player,args[4]));
                }
            }

            // NAME x y z (DIM) (color)
            if (args.length == 6) {
                // if NAME (not num)
                if (isNameContinue) {
                    return new Dest(Num.toInt(args[1]),Num.toInt(args[2]),Num.toInt(args[3]),args[4],args[0],args[5]);
                }
            }

            // if none of the above, empty destination
            return new Dest();
        }

        /**
         * returns a suggester for a destination at the pos (for turning into a destination with {@link dest#getDestArgs(DPlayer, String[], boolean)})
         * @param pos trimmed pos starting at the destination
         * @param args trimmed args starting at the destination
         */
        public static ArrayList<String> destSuggester(DPlayer player, int pos, String[] args, boolean reqName) {
            String current = Suggester.getCurrent(args,pos);
            ArrayList<String> suggester = new ArrayList<>();

            // (name) <x> (y) <z> (dimension) (color)

            // <NAME> OR <x>
            if (pos == 0) {
                suggester.add(Suggester.wrapQuotes("name"));
                if (!reqName) {
                    // suggest, only if name isn't required
                    suggester.addAll(Suggester.xyz(player, current, 3));
                }
            }

            // make sure there is a name if reqName is true
            // don't suggest further if a name isn't provided
            if (pos > 0 && Num.isNum(args[0]) && reqName) return suggester;

            // a boolean for checking if they are using a name alongside the coords
            boolean isName = false;
            // make sure the pos is greater than 1, because anything below that, there is no name
            if (pos >= 1) isName = !Num.isNum(args[0]);

            boolean nameContinue = isName;
            // when pos > 1, there can be 'name color', which it shouldn't suggest after that, so check to make sure
            if (pos > 1) nameContinue = isName && Num.isNum(args[1]);

            // NAME <x, color> OR x <y>
            if (pos == 1) {
                // NAME
                if (isName) {
                    suggester.addAll(Suggester.xyz(player,current,3));
                    suggester.addAll(Suggester.colors(player,current,false));
                }
                // else <y>
                else {
                    suggester.addAll(Suggester.xyz(player,current,2));
                }
            }

            // NAME x <y> OR x y <z, DIM>
            if (pos == 2) {
                // NAME
                if (isName) {
                    if (nameContinue) {
                        // Y
                        suggester.addAll(Suggester.xyz(player, current, 3));
                    }
                }
                // (z, DIM)
                else {
                    suggester.addAll(Suggester.xyz(player, current, 1));
                    suggester.addAll(Suggester.dims(current, false));
                }
            }

            // NAME x y <z, DIM, color> OR x y z <DIM>
            if (pos == 3) {
                // NAME
                if (isName) {
                    if (nameContinue) {
                        // <z, DIM, color>
                        suggester.addAll(Suggester.xyz(player, current, 1));
                        suggester.addAll(Suggester.dims(current, false));
                        suggester.addAll(Suggester.colors(player, current, false));
                    }
                }
                // DIM
                else if (Num.isNum(args[2])) {
                    suggester.addAll(Suggester.dims(current, true));
                }
            }

            // NAME x y z <DIM, color> OR NAME x z DIM <color>
            if (pos == 4) {
                // NAME
                if (isName && nameContinue) {
                    // (<DIM, color>
                    if (Num.isInt(args[3])) {
                        suggester.addAll(Suggester.dims(current,true));
                        suggester.addAll(Suggester.colors(player,current,true));
                    }
                    // <color>
                    else if (Dimension.getAllIDs().contains(args[3])) {
                        suggester.addAll(Suggester.colors(player,current,true));
                    }
                }
            }

            // NAME x y z DIM <color>
            if (pos == 5) {
                // NAME
                if (isName && nameContinue) {
                    // if contains Z and valid DIM
                    if (Num.isNum(args[3]) && Dimension.getAllIDs().contains(args[4])) {
                        // <color>
                        suggester.addAll(Suggester.colors(player,current,true));
                    }
                }
            }

            return suggester;
        }

        // SUGGESTERS AND EXECUTORS
        public static void setCMDExecutor(DPlayer player, String[] args) {
            if (args.length < 1) {
                player.sendMessage(CUtl.usage(Assets.cmdUsage.destSet));
                return;
            }
            boolean convert = false;
            String[] destArgs = args;
            // if last is convert remove the last entry in the destArgs
            if (args[args.length-1].equals("convert")) {
                convert = true;
                destArgs = Arrays.copyOf(args, args.length-1);
            }

            if (destArgs.length == 0) {
                player.sendMessage(CUtl.usage(Assets.cmdUsage.destSet));
                return;
            }
            // set the destination
            playerSet(player, getDestArgs(player, destArgs, false), convert);
        }
        public static ArrayList<String> setCMDSuggester(DPlayer player, int pos, String[] args) {
            // use the dest Suggester
            ArrayList<String> suggester = new ArrayList<>(destSuggester(player, pos, args, false));

            // if the args has a dimension, add convert on the end if not there already
            if (pos > 2 && !args[args.length-1].equalsIgnoreCase("convert") &&
                    Arrays.stream(args).anyMatch(s -> Dimension.getAllIDs().contains(s))) {
                suggester.add("convert");
            }

            return suggester;
        }
    }

    public static class saved {
        private static final int PER_PAGE = 7;

        public static final Lang LANG = new Lang("destination.saved.");

        public static CTxT BUTTON = LANG.btn().wrapper().color(Assets.mainColors.saved).click(ClickAction.of(ClickActions.RUN_COMMAND,"/jjcoor dest saved"))
                .hover(HoverAction.of(new CTxT(Assets.cmdUsage.destSaved).color(Assets.mainColors.saved).append("\n").append(LANG.hover())));

        public static CTxT GLOBAL_BUTTON = LANG.btn("global").wrapper().color(Assets.mainColors.global).click(ClickAction.of(ClickActions.RUN_COMMAND,"/jjcoor dest global"))
                .hover(HoverAction.of(new CTxT(Assets.cmdUsage.destGlobal).color(Assets.mainColors.global).append("\n").append(LANG.hover())));

        public static CTxT ADD_BUTTON = new CTxT("+").wrapper().color(Assets.mainColors.add).click(ClickAction.of(ClickActions.SUGGEST_COMMAND,"/jjcoor dest add "))
                .hover(HoverAction.of(new CTxT(Assets.cmdUsage.destAdd).color(Assets.mainColors.add).append("\n")
                        .append(LANG.hover("add",LANG.hover("add.2").color(Assets.mainColors.add)))));

        public static CTxT SAVE_BUTTON(String cmd) {
            return new CTxT("+").wrapper().color(Assets.mainColors.add).click(ClickAction.of(ClickActions.SUGGEST_COMMAND,cmd))
                    .hover(HoverAction.of(LANG.hover("save",LANG.hover("save.2").color(Assets.mainColors.add))));
        }
        public static CTxT EDIT_BUTTON(int click, String cmd) {
            return new CTxT(Assets.symbols.pencil).wrapper().color(Assets.mainColors.edit).click(ClickAction.of(click,cmd))
                    .hover(HoverAction.of(LANG.hover("edit",CUtl.LANG.get("destination")).color(Assets.mainColors.edit))).color(Assets.mainColors.edit);
        }

        /*
        all command executors and suggesters for SAVED
         */
        public static void CMDExecutor(DPlayer player, String[] args) {
            // make sure saving is enabled
            if (!Helper.checkEnabled(player).saving()) return;
            // UI
            if (args.length == 0) {
                UI(player, 1);
                return;
            }
            // UI (page)
            if (Num.isInt(args[0])) {
                UI(player,Num.toInt(args[0]));
                return;
            }

            // if there is -r, remove it and enable returning
            boolean Return = args[0].contains("-r");
            args[0] = args[0].replace("-r","");

            switch (args[0]) {
                case "edit" -> editCMDExecutor(player, Helper.trimStart(args, 1), false, Return);
                case "send" -> {
                    if (args.length == 2) player.sendMessage(CUtl.LANG.err("args"));
                    if (args.length == 3) {
                        // dest saved send (name)
                        Dest dest = new DestEntry(player, args[1], false);
                        if (dest.hasDestRequirements()) social.send.logic(player,args[2],dest);
                        else player.sendMessage(Destination.LANG.err("invalid"));
                    }
                }
                case "delete" -> {
                    if (args.length == 1) player.sendMessage(CUtl.LANG.err("args"));
                    if (args.length == 2) delete(Return,player,new DestEntry(player, args[1], false));
                }
                case "set" -> {
                    // if convert is there, convert
                    boolean convert = args.length == 3 && args[2].equals("convert");

                    if (args.length >= 2) dest.setSaved(player,args[1],false,convert);
                }
                case "add" -> addCMDExecutor(player, Helper.trimStart(args,1), false);
                default -> player.sendMessage(CUtl.usage(Assets.cmdUsage.destSaved));
            }
        }
        public static ArrayList<String> CMDSuggester(DPlayer player, int pos, String[] args) {
            ArrayList<String> suggester = new ArrayList<>();
            if (!Helper.checkEnabled(player).saving()) return suggester;
            // saved add
            // saved edit type name <arg>
            // saved send name <IGN>
            if (pos == 0) {
                suggester.add("add");
                suggester.add("edit");
                suggester.add("delete");
                suggester.add("send");
                suggester.add("set");
                return suggester;
            }
            // if -r is attached, remove it and continue with the suggester
            if (args[0].contains("-r")) args[0] = args[0].replace("-r","");
            // switch for logic
            switch (args[0]) {
                case "delete", "set" -> {
                    if (pos == 1) suggester.addAll(getCMDNames(getList(player)));
                    // add convert if setting
                    if (pos == 2 && args[0].equals("set")) suggester.add("convert");
                }
                case "send" -> {
                    // saved send (name)
                    if (pos == 1) suggester.addAll(getCMDNames(getList(player)));
                    // saved send name (player)
                    if (pos == 2) {
                        for (DPlayer s : Utl.getPlayers()) {
                            if (s.equals(player)) continue;
                            suggester.add(s.getName());
                        }
                    }
                }
                case "add" -> suggester.addAll(addCMDSuggester(player,pos-1, Helper.trimStart(args,1)));
                case "edit" -> suggester.addAll(editCMDSuggester(player, false,pos-1, Helper.trimStart(args,1)));
            }
            return suggester;
        }

        public static void globalCMDExecutor(DPlayer player, String[] args) {
            if (!Helper.checkEnabled(player).global()) return;

            // ui
            if (args.length == 0) {
                globalUI(player, 1);
                return;
            }

            // page nav
            if (Num.isNum(args[0])) {
                globalUI(player, Num.toInt(args[0]));
                return;
            }

            // global set
            if (args[0].equals("set")) {
                // if convert is there, convert
                boolean convert = args.length == 3 && args[2].equals("convert");

                // set the destination
                if (args.length >= 2) dest.setSaved(player,args[1],true,convert);
                // send usage message if not long enough
                else player.sendMessage(CUtl.usage(Assets.cmdUsage.destGlobal));
                // return to not execute any more code...
                return;
            }

            // PERMS FOR EDITING
            if (!Helper.checkEnabled(player).globalEditing()) return;
            switch (args[0]) {
                case "edit" -> editCMDExecutor(player, Helper.trimStart(args,1),true,false);
                case "delete" -> {
                    if (args.length == 1) player.sendMessage(CUtl.LANG.err("args"));
                    if (args.length == 2) delete(false,player,new DestEntry(player, args[1], true));
                }
                case "add" -> addCMDExecutor(player, Helper.trimStart(args,1), true);
                default -> player.sendMessage(CUtl.usage(Assets.cmdUsage.destGlobalPerms));
            }
        }
        public static ArrayList<String> globalCMDSuggester(DPlayer player, int pos, String[] args) {
            ArrayList<String> suggester = new ArrayList<>();

            if (pos == 0) {
                suggester.add("set");
                // enabled check
                if (!Helper.checkEnabled(player).globalEditing()) return suggester;
                suggester.add("add");
                suggester.add("edit");
                suggester.add("delete");
                return suggester;
            }

            if (args[0].equals("set")) {
                if (pos == 1) suggester.addAll(getCMDNames(FileData.getGlobal().getDestinations()));
                // add convert
                if (pos == 2) suggester.add("convert");
            }

            // enabled check
            if (!Helper.checkEnabled(player).globalEditing()) return suggester;
            switch (args[0]) {
                case "delete" -> {
                    if (pos == 1) suggester.addAll(getCMDNames(FileData.getGlobal().getDestinations()));
                }
                case "add" -> {
                    return addCMDSuggester(player,pos-1, Helper.trimStart(args,1),true);
                }
                case "edit" -> {
                    return editCMDSuggester(player,true,pos-1, Helper.trimStart(args,1));
                }
            }
            return suggester;
        }

        public static void editCMDExecutor(DPlayer player, String[] args, boolean global, boolean Return) {
            if (args.length == 0) return;
            // edit (name)
            if (args.length == 1) {
                editUI(player,new DestEntry(player, args[0], global));
                return;
            }
            // edit (type) (args)
            switch (args[0]) {
                case "name" -> {
                    if (args.length == 3) editName(Return, player, new DestEntry(player,args[1],global), args[2]);
                    else player.sendMessage(Destination.LANG.err("invalid"));
                }
                case "color" -> {
                    if (args.length == 3) setColor(player, new DestEntry(player,args[1],global), DHud.preset.DEFAULT_UI_SETTINGS, args[2], Return);
                    else player.sendMessage(Destination.LANG.err("invalid"));
                }
                case "colorui" -> {
                    if (args.length == 2) colorUI(player, DHud.preset.DEFAULT_UI_SETTINGS,args[1]);
                    if (args.length == 3) colorUI(player,args[2],args[1]);
                }
                case "order" -> {
                    if (args.length == 3) editOrder(Return, player, new DestEntry(player,args[1],global), args[2]);
                    else player.sendMessage(Destination.LANG.err("invalid"));
                }
                case "location" -> {
                    if (args.length == 2) player.sendMessage(Destination.LANG.err("invalid"));
                    // location (dimension)
                    if (args.length == 3 && !Num.isInt(args[2])) {
                        Loc loc = new Loc();
                        loc.setDimension(args[2]);
                        editLocation(Return,player,new DestEntry(player,args[1],global),loc);
                    }
                    // location x z
                    if (args.length == 4) editLocation(Return,player,new DestEntry(player,args[1],global),
                            new Loc(Num.toInt(args[2]), Num.toInt(args[3])));
                    if (args.length == 5) {
                        // location x, y, z
                        if (Num.isInt(args[4])) editLocation(Return,player,new DestEntry(player,args[1],global),
                                new Loc(Num.toInt(args[2]), Num.toInt(args[3]), Num.toInt(args[4])));
                        // location x, z, dim)
                        else editLocation(Return,player,new DestEntry(player,args[1],global),
                                new Loc(Num.toInt(args[2]), Num.toInt(args[3]), args[4]));
                    }
                    // location x, y, z, dim
                    if (args.length == 6) editLocation(Return,player,new DestEntry(player,args[1],global),
                            new Loc(Num.toInt(args[2]), Num.toInt(args[3]), Num.toInt(args[4]),args[5]));
                }
            }
        }
        public static ArrayList<String> editCMDSuggester(DPlayer player, boolean global, int pos, String[] args) {
            String current = Suggester.getCurrent(args,pos);
            ArrayList<String> suggester = new ArrayList<>();
            // saved edit (type)
            if (pos == 0) {
                suggester.add("location");
                suggester.add("color");
                suggester.add("name");
                suggester.add("order");
                return suggester;
            }
            // saved edit type (name)
            if (pos == 1) suggester.addAll(getCMDNames(global ? FileData.getGlobal().getDestinations() : getList(player)));
            // saved edit type name (<arg>)
            if (args[0].equalsIgnoreCase("location")) {
                if (pos == 2) {
                    suggester.addAll(Suggester.xyz(player,current,3));
                    suggester.addAll(Suggester.dims(current,true));
                }
                if (pos == 3) suggester.addAll(Suggester.xyz(player,current,2));
                if (pos == 4) {
                    suggester.addAll(Suggester.xyz(player,current,1));
                    suggester.addAll(Suggester.dims(current,false));
                }
                if (pos == 5 && Num.isInt(args[4])) {
                    suggester.addAll(Suggester.dims(current,true));
                }
                return suggester;
            }
            if (pos == 2) {
                if (args[0].equalsIgnoreCase("name")) {
                    suggester.add("\"name\"");
                    suggester.add(new DestEntry(player,args[1],global).getCMDName()); // current name to edit
                }
                if (args[0].equalsIgnoreCase("color"))
                    suggester.addAll(Suggester.colors(player,current,true));
                if (args[0].equalsIgnoreCase("order"))
                    suggester.add(String.valueOf(new DestEntry(player,args[1],global).getOrder())); //current order to edit
            }
            return suggester;
        }

        public static void addCMDExecutor(DPlayer player, String[] args, boolean global) {
            if (global ? !Helper.checkEnabled(player).globalEditing() : !Helper.checkEnabled(player).saving()) {
                return;
            }
            // if the arguments are empty, send a usage message and don't execute
            if (args.length < 1) {
                player.sendMessage(CUtl.usage(Assets.cmdUsage.destAdd));
                return;
            }

            add(player,new DestEntry(player,dest.getDestArgs(player,args,true),global));
        }
        public static ArrayList<String> addCMDSuggester(DPlayer player, int pos, String[] args) {
            return addCMDSuggester(player, pos, args, false);
        }
        private static ArrayList<String> addCMDSuggester(DPlayer player, int pos, String[] args, boolean global) {
            if (global ? !Helper.checkEnabled(player).globalEditing() : !Helper.checkEnabled(player).saving()) {
                return new ArrayList<>();
            }
            return dest.destSuggester(player,pos,args,true);
        }

        /**
         * destination helper
         */
        public static class DestEntry extends Dest {
            // dest helper
            private transient final ArrayList<Dest> list;
            private transient final DPlayer player;
            private transient Integer index;
            // figure out what type of destination it is on creation
            public transient final boolean global;

            /**
             * Dest from dest and list for dest
             * @param dest the destination
             * @param global weather it's a global destination or not
             */
            public DestEntry(DPlayer player, Dest dest, boolean global) {
                super(dest);
                // global dest list handling
                this.global = global;
                this.list = getListType(player, global);
                this.index = list.indexOf(getThis());
                this.player = player;
            }

            /**
             * Dest from name in the list
             * @param name name of the dest
             * @param global weather it's a global destination or not
             */
            public DestEntry(DPlayer player, String name, boolean global) {
                super();
                // global dest list handling
                this.global = global;
                this.list = getListType(player, global);
                this.player = player;
                // search for the destination using the name provided
                for (Dest entry: this.list) {
                    if (entry.getName().equals(name)) {
                        setDest(entry);
                        this.index = list.indexOf(entry);
                        break;
                    }
                }
            }

            /**
             * get the dest list depending on the global state
             */
            private static ArrayList<Dest> getListType(DPlayer player, boolean global) {
                return global ? FileData.getGlobal().getDestinations() : saved.getList(player);
            }

            /**
             * sets the destination
             */
            public void setDest(Dest dest) {
                setX(dest.getX());
                setY(dest.getY());
                setZ(dest.getZ());
                setDimension(dest.getDimension());
                setName(dest.getName());
                setColor(dest.getColor());
            }

            /**
             * saves changes from the List to file
             */
            private void save() {
                if (global) {
                    GlobalDest globalDest = FileData.getGlobal();
                    // set the list to the edited list
                    globalDest.setDestinations(list);
                    // save the global destinations to file
                    FileData.setGlobalDestinations(globalDest,true);

                } else player.getPData().getDEST().setSaved(list);
            }

            /**
             * updates the destination list and saves to file
             */
            public void update() {
                if (index >= 0) {
                    list.set(index, getThis());
                    save();
                }
            }

            /**
             * adds the destination to the list and saves to file if not already
             */
            public void add() {
                if (!list.contains(getThis())) {
                    list.add(getThis());
                    // update the index & save
                    index = list.indexOf(getThis());
                    save();
                }
            }

            /**
             * removes the destination from the list and saves to file
             */
            public void remove() {
                list.remove(getThis());
                save();
            }

            public ArrayList<Dest> getList() {
                return list;
            }

            /**
             * get name formatted for commands (wrapped in quotes)
             */
            public String getCMDName() {
                return Suggester.wrapQuotes(getName());
            }

            public int getOrder() {
                return index+1;
            }

            /**
             * sets the order of the destination, has to already be added to the list
             * @param order the new order, player format +1
             */
            public void setOrder(int order) {
                list.remove(getThis());
                // sub one because player entered order is one off
                order--;
                // make sure the order is not out of bounds
                if (order < 0) order = 0;
                if (order > list.size()) order = list.size();
                // set the index
                index = order;
                // Reinsert without overwriting the destination already at this index.
                list.add(index,getThis());
                // save the list
                update();
            }

            public Dest getThis() {
                return new Dest(this);
            }

            public boolean isGlobal() {
                return global;
            }

            /**
             * validates a destination, sends errors to the player if necessary
             * @return if errors were sent or not
             */
            public boolean sendErrors() {
                if (this.hasDestRequirements()) {
                    // if valid but name is too long
                    if (this.getName().length() > Helper.MAX_NAME) {
                        player.sendMessage(CUtl.LANG.err("length",Helper.MAX_NAME));
                        return true;
                    }
                    // valid, no errors
                    return false;
                }
                // send invalid error and return true
                player.sendMessage(Destination.LANG.err("invalid"));
                return true;
            }
        }

        /**
         * gets the player destination list
         */
        public static ArrayList<Dest> getList(DPlayer player) {
            return player.getPData().getDEST().getSaved();
        }

        /**
         * gets a list of command friendly names from a destination list
         * @return names surrounded by quotes
         */
        public static ArrayList<String> getCMDNames(ArrayList<Dest> list) {
            return list.stream().map(dest -> Suggester.wrapQuotes(dest.getName()))
                    .collect(Collectors.toCollection(ArrayList::new));
        }

        /**
         * gets all names from a destination list
         * @return list of names
         */
        public static ArrayList<String> getNames(ArrayList<Dest> list) {
            return list.stream().map(Dest::getName).collect(Collectors.toCollection(ArrayList::new));
        }

        /**
         * saves a new destination
         * @param destination the destination to save
         */
        public static void add(DPlayer player, DestEntry destination) {
            // format the color
            destination.setColor(CUtl.color.colorHandler(player,destination.getColor()));
            // if errors were sent (invalid), return
            if (destination.sendErrors()) return;
            // if there are the max amount of saved destinations
            if (destination.getList().size() >= FileData.getConfig().getDestination().getMaxSaved()) {
                player.sendMessage(LANG.err("max"));
                return;
            }
            // if there is a destination with the same name
            if (getNames(destination.getList()).contains(destination.getName())) {
                player.sendMessage(LANG.err("duplicate",new CTxT(destination.getName()).color(CUtl.s())));
                return;
            }

            // save the destination
            destination.add();
            String cmdName = destination.getCMDName();
            // buttons after the destination
            CTxT buttons = new CTxT(" ");
            // only show edit button if destination isn't global
            if (!destination.isGlobal()) buttons.append(EDIT_BUTTON(1,"/jjcoor dest saved edit "+cmdName)).append(" ");
            buttons.append(dest.setButtons(destination,
                    Dimension.canConvert(player.getDimension(),destination.getDimension())));

            player.sendMessage(CUtl.tag().append(LANG.msg("add",destination.getBadge().append(buttons))));
        }

        /**
         * deletes an existing destination
         * @param Return to return back to the saved UI or not
         * @param destination the destination to remove
         */
        public static void delete(boolean Return, DPlayer player, DestEntry destination) {
            ListPage<Dest> listPage = new ListPage<>(destination.getList(),PER_PAGE);
            // if errors were sent (invalid), return
            if (destination.sendErrors()) return;

            destination.remove();

            player.sendMessage(CUtl.tag().append(LANG.msg("delete",destination.getBadge())));
            // return back to the page that the destination was on
            if (Return) player.performCommand("jjcoor dest saved " + listPage.getPageOf(destination));
        }

        /**
         * edits a destination's name
         * @param Return to return to the destination edit UI or not
         * @param destination destination to edit
         * @param newName the new name for the destination
         */
        public static void editName(boolean Return, DPlayer player, DestEntry destination, String newName) {
            // if errors were sent (invalid), return
            if (destination.sendErrors()) return;
            // if there's already a destination with the new name
            if (getNames(destination.list).contains(newName)) {
                player.sendMessage(LANG.err("duplicate",new CTxT(newName).color(CUtl.s())));
                return;
            }

            // save the old name
            CTxT oldName = new CTxT(destination.getName()).color(CUtl.s());
            // change the name
            destination.setName(newName);
            // update the destination
            destination.update();
            // send a message
            player.sendMessage(CUtl.tag().append(LANG.msg("set",oldName,LANG.get("name"),new CTxT(newName).color(CUtl.s()))));
            // return to the edit screen
            if (Return) player.performCommand("jjcoor dest saved edit "+destination.getCMDName());
        }

        /**
         * edits a destination's order
         * @param Return to return to the destination edit UI or not
         * @param destination destination to edit
         * @param newOrderString the new order for the destination (as a string)
         */
        public static void editOrder(boolean Return, DPlayer player, DestEntry destination, String newOrderString) {
            // if errors were sent (invalid), return
            if (destination.sendErrors()) return;
            // make sure the new order is a number
            if (!Num.isInt(newOrderString)) {
                player.sendMessage(CUtl.LANG.err("number"));
                return;
            }
            // get the formatted name
            CTxT name = new CTxT(destination.getName()).color(CUtl.s());
            // set the order
            destination.setOrder(Num.toInt(newOrderString));
            // send the message
            player.sendMessage(CUtl.tag().append(LANG.msg("set",name,LANG.get("order"),new CTxT(String.valueOf(destination.getOrder())).color(CUtl.s()))));
            // return if needed
            if (Return) player.performCommand("jjcoor dest saved edit "+destination.getCMDName());
        }
        /**
         * edits a destination's location (xyz & dim)
         * @param Return to return to the destination edit UI or not
         * @param destination destination to edit
         * @param newLoc the new Loc for the destination
         */
        public static void editLocation(boolean Return, DPlayer player, DestEntry destination, Loc newLoc) {
            // if errors were sent (invalid), return
            if (destination.sendErrors()) return;

            // set only the location data to the Loc if there's coordinates
            if (newLoc.hasXYZ()) {
                destination.setX(newLoc.getX());
                destination.setY(newLoc.getY());
                destination.setZ(newLoc.getZ());
            }
            // set only the dimension data to the Loc if there is a dimension
            if (newLoc.getDimension() != null)
                destination.setDimension(newLoc.getDimension());
            // update the destination
            destination.update();
            // get the formatted name
            CTxT name = new CTxT(destination.getName()).color(CUtl.s());
            // send the message
            player.sendMessage(CUtl.tag().append(LANG.msg("set",name,LANG.get("location"),new CTxT(destination.getNamelessBadge()))));
            // return if needed
            if (Return) player.performCommand("jjcoor dest saved edit "+name);
        }

        /**
         * edits a destination's color, returns to colorUI
         * @param destination the destination to edit
         * @param UISettings the settings for the colorUI
         * @param newColor the color to set to
         * @param Return whether to return to the UI or not
         */
        public static void setColor(DPlayer player, DestEntry destination, String UISettings, String newColor, boolean Return) {
            // if errors were sent (invalid), return
            if (destination.sendErrors()) return;
            // handle color
            newColor = CUtl.color.colorHandler(player,newColor);
            // save the new color
            destination.setColor(newColor);
            // update the destination
            destination.update();
            // get the formatted name
            CTxT name = new CTxT(destination.getName()).color(CUtl.s());
            // show the color UI if returning, else send set message
            if (Return) colorUI(player,UISettings,destination.getName());
            else player.sendMessage(CUtl.tag().append(LANG.msg("set",name,LANG.get("color"),CUtl.color.getBadge(newColor))));
        }

        /**
         * destination colorUI
         * @param UISettings the color UI settings
         * @param name the name of the destination to edit
         */
        public static void colorUI(DPlayer player, String UISettings, String name) {
            if (player.openSettings("saved")) return;
            DestEntry destination = new DestEntry(player,name,false);
            // if errors were sent (invalid), return
            if (destination.sendErrors()) return;
            // get the current color
            String currentColor = destination.getColor();

            // build the message
            CTxT msg = new CTxT(" "), line = new CTxT("\n                               ").strikethrough(true);
            msg.append(LANG.ui("color",name).color(currentColor)).append(line).append("\n");
            // get the command name of the destination
            String cmdName = destination.getCMDName();
            msg.append(DHud.preset.colorEditor(currentColor,UISettings, DHud.preset.Type.saved,name,"/jjcoor dest saved edit colorui "+cmdName+" %s"))
                    .append("\n\n           ").append(CUtl.CButton.back("/jjcoor dest saved edit "+cmdName)).append(line);
            player.sendMessage(msg);
        }

        /**
         * UI for editing / viewing a destination
         * @param destination the destination to edit
         */
        public static void editUI(DPlayer player, DestEntry destination) {
            if (player.openSettings("saved")) return;
            // if errors were sent (invalid), return
            if (destination.sendErrors()) return;
            ListPage<Dest> listPage = new ListPage<>(new ArrayList<>(destination.getList()),PER_PAGE);
            // get the command name of the destination
            String cmdName = destination.getCMDName();

            // build the message
            CTxT msg = new CTxT(" "), line = new CTxT("\n                                             ").strikethrough(true);
            msg.append(LANG.ui("edit").color(Assets.mainColors.saved)).append(line).append("\n");
            msg
                    // order
                    .append(" ").append(new CTxT("#"+destination.getOrder()).wrapper().color(CUtl.p())
                            .hover(HoverAction.of(LANG.hover("edit",LANG.get("order").color(CUtl.p()))))
                            .click(ClickAction.of(ClickActions.SUGGEST_COMMAND,"/jjcoor dest saved edit-r order "+cmdName+" ")))
                    // name
                    .append(" ").append(new CTxT(destination.getName()).wrapper().color(CUtl.s())
                            .hover(HoverAction.of(LANG.hover("edit",LANG.get("name").color(CUtl.s()))))
                            .click(ClickAction.of(ClickActions.SUGGEST_COMMAND,"/jjcoor dest saved edit-r name "+cmdName+" ")))
                    // color
                    .append(" ").append(new CTxT(Assets.symbols.square).wrapper().color(destination.getColor())
                            .hover(HoverAction.of(LANG.hover("edit",LANG.get("color").color(destination.getColor()))))
                            .click(ClickAction.of(ClickActions.RUN_COMMAND, "/jjcoor dest saved edit colorui "+cmdName)))
                    // location
                    .append("\n\n ").append(new CTxT(Assets.symbols.pencil).wrapper().color(Assets.mainColors.edit)
                            .hover(HoverAction.of(LANG.hover("edit",LANG.get("location").color(Assets.mainColors.edit))))
                            .click(ClickAction.of(ClickActions.SUGGEST_COMMAND, "/jjcoor dest saved edit-r location "+cmdName+" ")))
                    .append(" ").append(new CTxT(destination.getNamelessBadge()))
                    .append("\n   ");
            // SEND BUTTON
            if (Helper.checkEnabled(player).send()) {
                msg.append(social.send.LANG.btn().wrapper().color(Assets.mainColors.send)
                        .click(ClickAction.of(ClickActions.SUGGEST_COMMAND,"/jjcoor dest saved send "+cmdName+" "))
                        .hover(HoverAction.of(new CTxT("/jjcoor dest saved send "+cmdName+" <player>").color(Assets.mainColors.send)
                                .append("\n").append(social.send.LANG.hover("saved"))))).append(" ");
            }
            // SET & CONVERT BUTTON
            msg
                    .append(dest.setButtons(destination,
                            Dimension.canConvert(player.getDimension(),destination.getDimension()))).append(" ")
                    .append("\n\n ")
                    .append(LANG.btn("delete").wrapper().color(DColors.DELETE)
                            .click(ClickAction.of(ClickActions.SUGGEST_COMMAND,"/jjcoor dest saved delete-r "+cmdName))
                            .hover(HoverAction.of(LANG.hover("delete",LANG.btn("delete").color(DColors.DELETE))))).append(" ")
                    //BACK
                    .append(CUtl.CButton.back("/jjcoor dest saved "+ listPage.getPageOf(destination)))
                    .append(line);
            player.sendMessage(msg);
        }

        /**
         * main saved destination UI
         * @param pg page to show
         */
        public static void UI(DPlayer player, int pg) {
            if (player.openSettings("saved")) return;
            ListPage<Dest> listPage = new ListPage<>(new ArrayList<>(getList(player)),PER_PAGE);
            // build the message
            CTxT msg = new CTxT(" "), line = new CTxT("\n                                             ").strikethrough(true);
            msg.append(LANG.ui().color(Assets.mainColors.saved)).append(line).append("\n");

            // for every destination in the current page
            for (Dest entry: listPage.getPage(pg)) {
                String cmdName = "\""+entry.getName()+"\"";
                msg.append(" ")
                        // BADGE
                        .append(entry.getBadge()).append(" ")
                        // EDIT
                        .append(EDIT_BUTTON(1,"/jjcoor dest saved edit " + cmdName)).append(" ")
                        // SET & convert
                        .append(dest.setButtons(entry,
                                Dimension.canConvert(player.getDimension(), entry.getDimension())))
                        .append("\n");
            }
            // no saved
            if (listPage.getPage(pg).isEmpty()) {
                msg.append(" ").append(LANG.ui("none")).append("\n ").append(LANG.ui("none.2",ADD_BUTTON)).append("\n");
            }
            msg.append("\n ");
            // add global button if enabled
            if (Helper.checkEnabled(player).global()) msg.append(new CTxT(Assets.symbols.global).wrapper().color(Assets.mainColors.global)
                    .hover(HoverAction.of(LANG.hover("global").color(Assets.mainColors.global)))
                    .click(ClickAction.of(ClickActions.RUN_COMMAND,"/jjcoor dest global")));
            // else add button
            else msg.append(ADD_BUTTON);
            msg
                    // nav buttons
                    .append(" ").append(listPage.getNavButtons(pg,"/jjcoor dest saved "))
                    // back button
                    .append(" ").append(CUtl.CButton.back("/jjcoor dest"))
                    .append(line);
            player.sendMessage(msg);
        }

        /**
         * global destinations UI
         * @param pg page to show
         */
        public static void globalUI(DPlayer player, int pg) {
            if (player.openSettings("global")) return;
            ListPage<Dest> listPage = new ListPage<>(new ArrayList<>(FileData.getGlobal().getDestinations()), PER_PAGE);
            // build the message
            CTxT msg = new CTxT(" "), line = new CTxT("\n                                             ").strikethrough(true);
            msg.append(LANG.ui("global").color(Assets.mainColors.global)).append(line).append("\n");
            // for every destination in the current page
            for (Dest entry : listPage.getPage(pg)) {
                msg.append(" ")
                        //BADGE
                        .append(entry.getBadge()).append(" ")
                        // SET & convert
                        .append(dest.setButtons(entry,
                                Dimension.canConvert(player.getDimension(), entry.getDimension())))
                        .append("\n");
            }
            // no saved
            if (listPage.getPage(pg).isEmpty()) {
                msg.append(" ").append(LANG.ui("global.none")).append("\n");
            }
            // bottom row
            msg.append("\n ")
                    // LOCAL BUTTON
                    .append(new CTxT(Assets.symbols.local).wrapper().color(Assets.mainColors.saved)
                            .hover(HoverAction.of(LANG.hover("local").color(Assets.mainColors.saved)))
                            .click(ClickAction.of(ClickActions.RUN_COMMAND, "/jjcoor dest saved")))
                    // nav buttons
                    .append(" ").append(listPage.getNavButtons(pg, "/jjcoor dest global "))
                    // back button
                    .append(" ").append(CUtl.CButton.back("/jjcoor dest"))
                    .append(line);
            player.sendMessage(msg);
        }
    }

    public static class lastdeath {
        private static final int PER_PAGE = 4;

        public static final Lang LANG = new Lang("destination.lastdeath.");

        public static CTxT BUTTON = LANG.btn().wrapper().color(Assets.mainColors.lastdeath)
                .click(ClickAction.of(ClickActions.RUN_COMMAND,"/jjcoor dest lastdeath"))
                .hover(HoverAction.of(new CTxT(Assets.cmdUsage.destLastdeath).color(Assets.mainColors.lastdeath).append("\n").append(LANG.hover())));

        public static void CMDExecutor(DPlayer player, String[] args) {
            if (!Helper.checkEnabled(player).lastdeath()) return;
            if (args.length == 0) {
                UI(player,1);
                return;
            }
            if (args.length == 1 && Num.isInt(args[0])) {
                UI(player,Integer.parseInt(args[0]));
                return;
            }
            player.sendMessage(CUtl.usage(Assets.cmdUsage.destLastdeath));
        }

        /**
         * adds another location to the death list
         * @param loc Loc to add
         */
        public static void add(DPlayer player, Loc loc) {
            ArrayList<Loc> deaths = (ArrayList<Loc>) player.getPData().getDEST().getLastdeath();
            if (Dimension.checkValid(loc.getDimension())) {
                //add to the top of the list
                deaths.add(0,loc);
                // WHILE more than max, remove the last entry (to deal with the size changing to be smaller in the future)
                while (deaths.size() > FileData.getConfig().getDestination().getLastDeath().getMaxDeaths()) deaths.remove(deaths.size()-1);
            }
            player.getPData().getDEST().setLastdeath(deaths);
        }

        /**
         * the LastDeath UI
         * @param pg pg to display
         */
        public static void UI(DPlayer player, int pg) {
            if (player.openSettings("lastdeath")) return;
            Helper.ListPage<Loc> listPage = new Helper.ListPage<>((ArrayList<Loc>)player.getPData().getDEST().getLastdeath(),PER_PAGE);
            CTxT msg = new CTxT(""), line = new CTxT("\n                                   ").strikethrough(true);
            msg.append(" ").append(LANG.ui().color(Assets.mainColors.lastdeath)).append(line).append("\n ");
            // display the list
            for (Loc loc: listPage.getPage(pg)) {
                String dim = loc.getDimension();
                msg.append(loc.getBadge()).append("\n  ")
                        .append(saved.SAVE_BUTTON("/jjcoor dest add \""+Dimension.getName(dim).toLowerCase()+"_death\" "+loc.toCMD()+" \""+Dimension.getColor(dim)+"\""))
                        .append(" ").append(dest.setButtons(new Dest(loc,null,null),
                                Dimension.canConvert(player.getDimension(),dim)));
                msg.append("\n ");
            }
            // if empty
            if (listPage.getPage(pg).isEmpty()) msg.append(LANG.ui("no_deaths").color(DColors.GRAY)).append("\n");
            msg.append("\n ");
            //button nav if there are more last deaths than what can fit on one page
            if (listPage.getList().size() > PER_PAGE)
                    msg.append(listPage.getNavButtons(pg,"/jjcoor dest lastdeath ")).append(" ");
            msg.append(CUtl.CButton.back("/jjcoor dest")).append(line);
            player.sendMessage(msg);
        }
    }

    public static class social {

        /**
         * returns if there is a social cooldown for the player or not, and if there is send an error message
         * @return if there is a social cooldown or not
         */
        public static boolean cooldown(DPlayer player) {
            if (player.getPCache().getSocialCooldown() != null) {
                player.sendMessage(CUtl.LANG.err("social.cooldown"));
                return true;
            }
            return false;
        }

        public static class send {

            public static final Lang LANG = new Lang("destination.send.");

            public static CTxT BUTTON = LANG.btn().wrapper().color(Assets.mainColors.send)
                    .click(ClickAction.of(ClickActions.SUGGEST_COMMAND,"/jjcoor dest send "))
                    .hover(HoverAction.of(new CTxT(Assets.cmdUsage.destSend).color(Assets.mainColors.send).append("\n").append(LANG.hover())));

            public static void CMDExecutor(DPlayer player, String[] args) {
                // enabled check
                if (!Helper.checkEnabled(player).send()) return;
                if (args.length == 0 || args[0].isBlank()) {
                    player.sendMessage(CUtl.usage(Assets.cmdUsage.destSend));
                    return;
                }
                // send <IGN>
                if (args.length == 1) {
                    logic(player,args[0],new Dest(player,null,null));
                    return;
                }
                if (args[1].equalsIgnoreCase("saved") && args.length != 3) {
                    player.sendMessage(CUtl.usage(Assets.cmdUsage.destSend));
                    return;
                }
                // send <IGN> <name>
                if (args.length == 2) {
                    logic(player,args[0],new Dest(player,args[1],null));
                    return;
                }

                if (args[1].equalsIgnoreCase("saved")) {
                    // check if enabled
                    if (!Helper.checkEnabled(player).saving()) return;
                    // send <IGN> saved <name>
                    if (args.length == 3) {
                        // get the dest and the loc from the dest
                        saved.DestEntry dest = new saved.DestEntry(player,args[2],false);
                        logic(player,args[0],dest);
                        return;
                    }
                }

                // send <IGN> <xyz or xy> (dimension)
                // send <IGN> (name) <xyz or xy> (dimension) (color)

                // trim out the IGN
                String[] destArgs = Helper.trimStart(args,1);
                // use dest args
                logic(player, args[0], dest.getDestArgs(player,destArgs,false));
            }

            public static ArrayList<String> CMDSuggester(DPlayer player, int pos, String[] args) {
                ArrayList<String> suggester = new ArrayList<>();
                // enabled check
                if (!Helper.checkEnabled(player).send()) return suggester;

                // send <player> (name) <x> (y) <z> (dimension) (color)

                // send (player)
                if (pos == 0) {
                    suggester.addAll(Suggester.players(player));
                }
                // send (dest)
                else {
                    suggester.addAll(dest.destSuggester(player,pos-1,Helper.trimStart(args,1),false));
                }

                return suggester;
            }

            /**
             * the main logic for sending Locs between players
             * @param player the player sending the Loc
             * @param targetPlayer the player string receiving the Loc
             * @param dest Loc to send
             */
            public static void logic(DPlayer player, String targetPlayer, Dest dest) {
                // get the target player from string
                DPlayer target = new DPlayer(targetPlayer);
                // remove bad data
                // cooldown check
                if (cooldown(player)) return;
                if (!target.isValid()) {
                    player.sendMessage(CUtl.LANG.err("player", new CTxT(targetPlayer).color(CUtl.s())));
                    return;
                }
                if (target.equals(player)) {
                    player.sendMessage(LANG.err("self"));
                    return;
                }
                // Check both endpoints before sharing a location.
                if (!player.allows("send") || !target.allows("send")) {
                    player.sendMessage(LANG.err("target_disabled",new CTxT(target.getName()).color(CUtl.s())));
                    return;
                }
                // LOC VALIDATION
                // custom name too long
                if (dest.getName() != null &&
                        dest.getName().length() > Helper.MAX_NAME) {
                    player.sendMessage(CUtl.LANG.err("length",Helper.MAX_NAME));
                    return;
                }
                // invalid coordinates
                if (!dest.hasXYZ()) {
                    player.sendMessage(CUtl.LANG.err("coordinates"));
                    return;
                }
                // invalid dimension
                if (!Dimension.checkValid(dest.getDimension())) {
                    player.sendMessage(CUtl.LANG.err("dimension"));
                    return;
                }

                // LOGIC
                // add the cooldown
                player.getPCache().setSocialCooldown(FileData.getConfig().getSocial().getCooldown());

                Dest shared = new Dest(dest);
                target.runOwned(() -> {
                    if (!target.allows("send") || !player.allows("send")) return;
                    DHud.inbox.addDest(target, player, 999, shared);
                    target.sendMessage(CUtl.tag().append(LANG.msg("sent_target",
                            new CTxT(player.getName()).color(CUtl.s()), getSendTxt(target, shared))));
                    player.runOwned(() -> player.sendMessage(CUtl.tag().append(LANG.msg("sent",
                            new CTxT(target.getName()).color(CUtl.s()), new CTxT("\n ").append(shared.getBadge())))));
                });
            }

            /**
             * gets the sent Loc as a CTxt for the receiver
             * @param dest the Loc to display
             * @return the CTxT built
             */
            public static CTxT getSendTxt(DPlayer player, Dest dest) {
                CTxT txt = new CTxT("").append(dest.getBadge()).append(" ");
                // if color is null, empty string
                String colorCMD = dest.getColor() == null ? "" : "\""+dest.getColor()+"\"";
                // if no name, have the placeholder name for the player to change it later
                String nameCMD = dest.getName() == null ? Suggester.wrapQuotes(LANG.get("default_save_name")) : Suggester.wrapQuotes(dest.getName());
                // wrap the dimension in quotes
                String dimCMD = Suggester.wrapQuotes(dest.getDimension());
                // ADD
                if (Helper.checkEnabled(player).saving())
                    txt.append(saved.SAVE_BUTTON("/jjcoor dest saved add "+ nameCMD +" "+dest.getXYZ()+" "+dimCMD+" "+colorCMD)).append(" ");
                // SET & CONVERT
                txt.append(Destination.dest.setButtons(dest,
                        Dimension.canConvert(player.getDimension(),dest.getDimension())));
                return txt;
            }
        }

        public static class track {

            public static final Lang LANG = new Lang("destination.track.");

            public static CTxT BUTTON(boolean x) {
                String color = x ? DColors.DELETE : DColors.DISABLED;

                return new CTxT("")
                        .append(LANG.btn().wrapper().color(Assets.mainColors.track)
                                .click(ClickAction.of(ClickActions.SUGGEST_COMMAND,"/jjcoor dest track set"))
                                .hover(HoverAction.of(new CTxT(Assets.cmdUsage.destTrack).color(Assets.mainColors.track).append("\n").append(LANG.hover()))))
                        .append(new CTxT(Assets.symbols.x).wrapper().color(color).click(ClickAction.of(x? 1:0,"/jjcoor dest track clear"))
                                .hover(HoverAction.of(new CTxT(Assets.cmdUsage.destTrackClear).color(color).append("\n").append(LANG.hover("clear")))));
            }

            public static void CMDExecutor(DPlayer player, String[] args) {
                if (!Helper.checkEnabled(player).track()) return;
                //dest track
                if (args.length == 1 && args[0].equalsIgnoreCase("clear")) {
                    clear(player, 1);
                    return;
                }
                if (args.length == 2) {
                    // if there is -r, remove it and enable returning
                    boolean Return = args[0].contains("-r");
                    args[0] = args[0].replace("-r","");

                    switch (args[0]) {
                        case "accept" -> process(player, args[1], ProcessType.accept, Return);
                        case "deny" -> process(player, args[1], ProcessType.deny, Return);
                        case "cancel" -> process(player, args[1], ProcessType.cancel, Return);
                        case "set" -> initialize(player, args[1]);
                        default -> player.sendMessage(CUtl.usage(Assets.cmdUsage.destTrack));
                    }
                } else player.sendMessage(CUtl.usage(Assets.cmdUsage.destTrack));
            }
            public static ArrayList<String> CMDSuggester(DPlayer player, int pos, String[] args) {
                ArrayList<String> suggester = new ArrayList<>();
                // track (clear*|set|cancel*|accept*|deny*)
                if (pos == 0) {
                    if (hasTargetEntry(player)) suggester.add("clear");
                    suggester.add("set");
                    if (DHud.inbox.getAllType(player, DHud.inbox.Type.track_pending)!=null) suggester.add("cancel");
                    if (DHud.inbox.getAllType(player, DHud.inbox.Type.track_request)!=null) {
                        suggester.add("accept");
                        suggester.add("deny");
                    }
                }
                if (pos == 1) {
                    switch (args[0]) {
                        // track set <plauer>
                        case "set" -> suggester.addAll(Suggester.players(player));
                        // track accept/deny <target>
                        case "accept", "deny" -> {
                            // get all track requests
                            ArrayList<HashMap<String,String>> matches = DHud.inbox.getAllType(player, DHud.inbox.Type.track_request);
                            // if there are any display the names
                            if (matches != null) {
                                for (HashMap<String, String> entry : matches)
                                    suggester.add(entry.get("player_name"));
                            }
                        }
                        case "cancel" -> {
                            // get all track pendings
                            ArrayList<HashMap<String,String>> matches = DHud.inbox.getAllType(player, DHud.inbox.Type.track_pending);
                            // if there are any display the names
                            if (matches != null) {
                                for (HashMap<String,String> entry:matches)
                                    suggester.add(entry.get("player_name"));
                            }
                        }
                    }
                }
                return suggester;
            }

            /**
             * the types of track processing
             */
            public enum ProcessType {
                accept,
                deny,
                cancel
            }

            /**
             * returns the current tracking target as a player
             * @return the target
             */
            public static DPlayer getTarget(DPlayer player) {
                // get from cache, called from loop
                String track = player.getPCache().getDEST().getTracking();
                if (track == null) return new DPlayer();
                DPlayer target = new DPlayer(track);
                String key = target.trackingKey();
                return key != null && key.equals(player.getPCache().getDEST().grant()) && player.allows("track")
                        ? target : new DPlayer();
            }

            /**
             * if the player has an entry in the target section (NOT IF ITS VALID OR NOT)
             */
            public static boolean hasTargetEntry(DPlayer player) {
                return player.getPCache().getDEST().getTracking() != null;
            }

            /**
             * clear the tracker with a reason
             * @param reason 1 = command clear, 2 = tracking off, 3 = target tracking off
             */
            public static void clear(DPlayer player, int reason) {
                // nothing to clear
                if (!hasTargetEntry(player)) {
                    player.sendMessage(LANG.err("cleared"));
                    return;
                }
                // get the reason for clearing
                CTxT reasonTxT = LANG.msg("cleared." + switch (reason) {
                    case 2 -> "tracking_off";
                    case 3 -> "tracking_off_target";
                    default -> "command";
                }).color(DColors.EXTRA_INFO);
                // clear the tracker
                clear(player);
                // send the message
                player.sendMessage(CUtl.tag().append(LANG.msg("cleared",reasonTxT)));
            }

            /**
             * clears the tracker
             */
            public static void clear(DPlayer player) {
                // clear everything to do with tracking in the msg data system
                for (String key: player.getPCache().getMsgKeys())
                    if (key.contains("tracking")) player.getPCache().setMsg(key,0);
                // remove the target
                player.getPData().getDEST().setTracking(null);
            }

            /**
             * sets the tracker to the target player with a message
             * @param player the person tracking
             * @param target the target
             */
            public static void set(DPlayer player, DPlayer target) {
                String key = target.trackingKey();
                if (key != null && target.allows("instant")) grant(player, target, key);
            }

            private static void grant(DPlayer player, DPlayer target, String key) {
                if (key == null || !key.equals(target.trackingKey()) || !player.allows("track")) return;
                String id = FileData.getConfig().getOnline() ? target.getUUID() : target.getName();
                player.getPData().getDEST().setTracking(id, key);
                // get both players as CTxT
                CTxT playerTxT = new CTxT(player.getName()).color(CUtl.s()), targetTxT = new CTxT(target.getName()).color(CUtl.s());
                // send messages to both target and tracker
                player.sendMessage(CUtl.tag().append(LANG.msg("set",targetTxT)));
                target.sendMessage(CUtl.tag().append(LANG.msg("accept",playerTxT)));
            }

            /**
             * logic for initializing a tracking request between 2 players
             * @param player the tracker
             * @param target_string the target (as a string)
             */
            public static void initialize(DPlayer player, String target_string) {
                DPlayer target = new DPlayer(target_string);
                // cooldown check
                if (cooldown(player)) return;
                // bad data check
                if (!target.isValid()) {
                    player.sendMessage(CUtl.LANG.err("player", new CTxT(target_string).color(CUtl.s())));
                    return;
                }
                if (target.equals(player)) {
                    player.sendMessage(LANG.err("self"));
                    return;
                }
                if (!player.allows("track") || !target.allows("track")) {
                    player.sendMessage(LANG.err("target_disabled",target.getHighlightedName()));
                    return;
                }
                // tracking request already pending
                if (DHud.inbox.search(player, DHud.inbox.Type.track_pending,"player_uuid",target.getUUID()) != null) {
                    player.sendMessage(LANG.err("pending",target.getHighlightedName()));
                    return;
                }
                // already tracking the target
                if (getTarget(player).isValid() && Objects.equals(getTarget(player), target)) {
                    player.sendMessage(LANG.err("already_tracking",target.getHighlightedName()));
                    return;
                }

                // logic

                // add the cooldown
                player.getPCache().setSocialCooldown(FileData.getConfig().getSocial().getCooldown());

                if (target.allows("instant")) {
                    set(player, target);
                    return;
                }
                // add the tracking to the inbox
                DHud.inbox.addTracking(target,player,300);
                // send the messages
                player.sendMessage(CUtl.tag().append(LANG.msg("request",target.getHighlightedName())).append("\n ")
                        .append(LANG.msg("expire",300).color(DColors.EXTRA_INFO).italic(true)));

                target.sendMessage(CUtl.tag().append(LANG.msg("request_target",player.getHighlightedName())).append("\n ")
                        .append(CUtl.LANG.btn("accept").wrapper().color(DColors.YES)
                                .click(ClickAction.of(ClickActions.RUN_COMMAND,"/jjcoor dest track accept "+player.getName()))
                                .hover(HoverAction.of(CUtl.LANG.hover("accept")))).append(" ")
                        .append(CUtl.LANG.btn("deny").wrapper().color(DColors.NO)
                                .click(ClickAction.of(ClickActions.RUN_COMMAND,"/jjcoor dest track deny "+player.getName()))
                                .hover(HoverAction.of(CUtl.LANG.hover("deny")))));
            }

            /**
             * processes a tracking request
             * @param tracker the target
             * @param type the type of processing
             * @param Return if it should return to the inbox or not
             */
            public static void process(DPlayer player, String tracker, ProcessType type, boolean Return) {
                // processing both accepting and denying @ same time because the code is so similar
                // removing bad data woo
                DPlayer target = new DPlayer(tracker);
                // if player in questions is null
                if (!target.isValid()) {
                    player.sendMessage(CUtl.LANG.err("player",new CTxT(tracker).color(CUtl.s())));
                    return;
                }
                if (player.equals(target)) {
                    player.sendMessage(LANG.err("self"));
                    return;
                }

                boolean cancel = type == ProcessType.cancel;
                var localType = cancel ? DHud.inbox.Type.track_pending : DHud.inbox.Type.track_request;
                var opposite = cancel ? DHud.inbox.Type.track_request : DHud.inbox.Type.track_pending;
                var entry = DHud.inbox.search(player, localType, "player_uuid", target.getUUID());
                if (entry == null) {
                    player.sendMessage(LANG.err("none", target.getHighlightedName()));
                    return;
                }
                String id = entry.get("id");
                String acceptedKey = player.trackingKey();
                DHud.inbox.removeEntry(player, entry);
                target.runOwned(() -> {
                    var match = DHud.inbox.search(target, opposite, "id", id);
                    if (match == null || !player.getUUID().equals(match.get("player_uuid"))) {
                        player.sendMessage(LANG.err("none", target.getHighlightedName()));
                        return;
                    }
                    DHud.inbox.removeEntry(target, match);
                    if (type == ProcessType.accept) {
                        if (!target.allows("track") || !player.allows("track")) return;
                        grant(target, player, acceptedKey);
                    } else if (type == ProcessType.deny) {
                        target.sendMessage(CUtl.tag().append(LANG.msg("denied", player.getHighlightedName())));
                        player.sendMessage(CUtl.tag().append(LANG.msg("deny", target.getHighlightedName())));
                    } else {
                        player.sendMessage(CUtl.tag().append(LANG.msg("cancel", target.getHighlightedName())));
                        target.sendMessage(CUtl.tag().append(LANG.msg("canceled", player.getHighlightedName())));
                    }
                });
                if (Return) player.performCommand("jjcoor inbox");
            }
            /**
             * logic for sending temporary tracking messages to player
             */
            public static void logic(DPlayer player) {
                // if there isn't an entry in the tracking
                if (!hasTargetEntry(player)) return;
                // INFO (null if not sent, not if otherwise)
                // tracking.offline = target offline
                // tracking.dimension = not in same dimension & cant convert (trail cold)
                // tracking.converted = tracker converted message

                // if the server turned social off / player has tracking disabled
                if (!Helper.checkEnabled(player).track()) {
                    Destination.social.track.clear(player, 2);
                    return;
                }
                DPlayer target = new DPlayer(player.getPCache().getDEST().getTracking());
                // clear if tracking oneself, dunno how its possible, but it happened before
                if (target.equals(player)) {
                    Destination.social.track.clear(player);
                    return;
                }
                // if the target is null, means the player cant be found, probably offline
                if (!target.isValid()) {
                    if (player.getPCache().getMsg("tracking.offline") == 0) {
                        // the offline message hasn't been sent
                        player.sendMessage(CUtl.tag().append(LANG.msg("target_offline")));
                        player.getPCache().setMsg("tracking.offline", 1);
                        // reset all other messages
                        player.getPCache().setMsg("tracking.converted",0);
                        player.getPCache().setMsg("tracking.dimension",0);
                    }
                    return;
                }
                // target turned off tracking
                if (!target.allows("track") || !java.util.Objects.equals(target.trackingKey(), player.getPCache().getDEST().grant())) {
                    Destination.social.track.clear(player,3);
                    return;
                }
                // ------- TRACKING IS ON -------
                // if the offline message was sent, reset it and send the back message
                if (player.getPCache().getMsg("tracking.offline") != 0) {
                    player.sendMessage(CUtl.tag().append(LANG.msg("resumed"))); // tracking resumed msg
                    player.getPCache().setMsg("tracking.offline",0);
                }
                // target is in the same dimension as the player
                if (target.getDimension().equals(player.getDimension())) {
                    // if convert message has been sent before
                    if (player.getPCache().getMsg("tracking.converted") != 0) {
                        // send convert message to let player know the tracker was converted back to local dimension
                        player.sendMessage(CUtl.tag().append(Destination.LANG.msg("autoconvert.tracking",
                                Destination.LANG.msg("autoconvert.tracking.2",
                                                new CTxT(Dimension.getName(target.getDimension())).italic(true).color(Dimension.getColor(target.getDimension()))))));
                        player.getPCache().setMsg("tracking.converted",0);
                    }
                    // if tracking was stopped before
                    if (player.getPCache().getMsg("tracking.dimension") != 0) {
                        /// send resume message to let player know the tracker was enabled again
                        player.sendMessage(CUtl.tag().append(LANG.msg("resumed")));
                        player.getPCache().setMsg("tracking.dimension",0);
                    }
                    return;
                }
                // ------- target isn't in the same dimension as the player -------
                // if AUTOCONVERT IS ON AND CONVERTIBLE
                if (player.getPCache().getDEST().getDestSettings().getAutoconvert() &&
                        Dimension.canConvert(player.getDimension(),target.getDimension())) {
                    // send the tracking resumed message if tracking was disabled from dimension differences (autoconvert was enabled midway, ect.)
                    if (player.getPCache().getMsg("tracking.dimension") != 0) {
                        player.sendMessage(CUtl.tag().append(LANG.msg("resumed")));
                        player.getPCache().setMsg("tracking.dimension",0);
                    }
                    // send the convert message if it hasn't been sent
                    if (player.getPCache().getMsg("tracking.converted") == 0) {
                        player.sendMessage(CUtl.tag().append(Destination.LANG.msg("autoconvert.tracking",
                                Destination.LANG.msg("autoconvert.tracking.2",
                                        new CTxT(Dimension.getName(target.getDimension())).italic(true).color(Dimension.getColor(target.getDimension()))))));
                        // change the status on the convert message
                        player.getPCache().setMsg("tracking.converted",1);
                    }
                } else if (player.getPCache().getMsg("tracking.dimension") == 0) {
                    // if not convertible or AutoConvert is off, & the dimension difference message hasn't been sent,
                    // send the dimension message
                    player.sendMessage(CUtl.tag().append(LANG.msg("target_dimension",
                            Destination.LANG.msg("autoconvert.tracking.2",
                                            new CTxT(Dimension.getName(target.getDimension())).italic(true).color(Dimension.getColor(target.getDimension()))))));
                    player.getPCache().setMsg("tracking.dimension", 1);
                    // make sure the converted msg is reset
                    player.getPCache().setMsg("tracking.converted", 0);
                }
            }
        }
    }

    public static class settings {
        public static final Lang LANG = new Lang("destination.setting.");
        /**
         * the main button for destination SETTINGS
         */
        public static CTxT BUTTON = CUtl.LANG.btn("settings").wrapper().color(Assets.mainColors.setting)
                .click(ClickAction.of(ClickActions.RUN_COMMAND,"/jjcoor dest settings"))
                .hover(HoverAction.of(new CTxT(Assets.cmdUsage.destSettings).color(Assets.mainColors.setting).append("\n")
                        .append(CUtl.LANG.hover("settings",CUtl.LANG.get("destination")))));
        public static void CMDExecutor(DPlayer player, String[] args) {
            // UI
            if (args.length == 0) {
                UI(player, null);
                return;
            }
            // if there is -r, remove it and enable returning
            boolean Return = args[0].contains("-r");
            args[0] = args[0].replace("-r","");

            // RESET
            if (args[0].equals("reset")) {
                if (args.length == 1) reset(player,Setting.none,Return);
                    // reset (module) - per module
                else reset(player, Setting.get(args[1]),Return);
            }
            // SET
            if (args[0].equals("set")) {
                if (args.length != 3) player.sendMessage(CUtl.error("args"));
                // else set
                else change(player, Setting.get(args[1]),args[2],Return);
            }
            if (args[0].equals("colorui")) {
                if (args.length == 3) colorUI(player,args[2],Setting.get(args[1]));
            }
        }
        public static ArrayList<String> CMDSuggester(DPlayer player, int pos, String[] args) {
            ArrayList<String> suggester = new ArrayList<>();
            // base
            if (pos == 0) {
                suggester.add("set");
                suggester.add("reset");
                return suggester;
            }
            // if -r is attached, remove it and continue with the suggester
            args[0] = args[0].replaceAll("-r", "");
            // settings (set, reset)
            if (pos == 1) {
                // add all settings
                for (Setting s: Setting.values())
                    suggester.add(s.toString());
                // remove none as it was added when adding all settings
                suggester.remove(Setting.none.toString());
            }
            // settings set (type)
            if (pos == 2 && args[0].equalsIgnoreCase("set")) {
                Setting setting = Setting.get(args[1]);
                // boolean settings
                if (Setting.bool().contains(setting)) {
                    suggester.add("on");
                    suggester.add("off");
                }
                // color settings
                if (Setting.colors().contains(setting))
                    suggester.addAll(Suggester.colors(player,Suggester.getCurrent(args,pos),true));
                // tracking request
                if (setting.equals(Setting.features__track_request_mode))
                    suggester.addAll(Enums.toStringList(TrackingRequestMode.values()));
                // autoclear.rad
                if (setting.equals(Setting.autoclear_rad))
                    suggester.add("0");
            }
            return suggester;
        }
        /**
         * gets the config state from the Setting
         * @param setting setting to get
         * @return the current config value for the setting
         */
        public static Object getConfig(Setting setting) {
            return PlayerData.getDefaults().getDEST().getSetting(setting);
        }
        /**
         * resets the setting to the config state
         * @param setting setting to reset
         * @param Return to return back to the settings UI
         */
        public static void reset(DPlayer player, Setting setting, boolean Return) {
            // reset all
            if (setting.equals(Setting.none)) {
                // reset every setting
                for (Setting s : Setting.values()) player.getPData().getDEST().setSetting(s,getConfig(s));
            } else {
                // else reset the selected setting
                player.getPData().getDEST().setSetting(setting,getConfig(setting));
            }
            // reset every setting that has children
            // also reset autoclear RAD if autoclear
            if (setting.equals(Setting.autoclear))
                player.getPData().getDEST().setSetting( Setting.autoclear_rad,getConfig(Setting.autoclear_rad));
            // resetting particle settings, reset the color
            if (Setting.particles().contains(setting))
                player.getPData().getDEST().setSetting(Setting.get(setting+"_color"),getConfig(Setting.get(setting+"_color")));
            // reset track mode for track reset
            if (setting.equals(Setting.features__track))
                player.getPData().getDEST().setSetting( Setting.features__track_request_mode,getConfig(Setting.features__track_request_mode));

            CTxT msg = CUtl.tag().append(CUtl.LANG.msg("reset",LANG.get(setting.toString()).color(CUtl.s())));
            if (setting.equals(Setting.none)) msg = CUtl.tag().append(LANG.msg("reset_all",CUtl.LANG.btn("all").color(DColors.DELETE)));

            if (Return) UI(player, msg);
            else player.sendMessage(msg);
        }

        /**
         * code for changing Destination settings
         * @param setting the setting to change
         * @param state the new state for the setting
         * @param Return to return back to the settings UI
         */
        public static void change(DPlayer player, Setting setting, String state, boolean Return) {
            boolean bool = state.equals("on");
            CTxT setTxT = new CTxT("");
            // custom setter for custom settings
            if (setting.equals(Setting.autoclear_rad)) {
                if (!Helper.Num.isInt(state)) {
                    player.sendMessage(CUtl.LANG.err("number"));
                    return;
                }
                int i = Math.max(Math.min(Num.toInt(state),15),1);
                player.getPData().getDEST().setSetting(Setting.autoclear_rad,i);
                setTxT.append(new CTxT(String.valueOf(i)).color(CUtl.toggleColor((boolean) player.getPData().getDEST().getSetting(Setting.autoclear))));
            }
            // req mode set
            if (setting.equals(Setting.features__track_request_mode)) {
                player.getPData().getDEST().setSetting( setting, Enums.get(state,Setting.TrackingRequestMode.class));
                setTxT.append(LANG.get(setting +"."+ Enums.get(state,Setting.TrackingRequestMode.class)).color(CUtl.s()));
            }
            // color set
            if (Setting.colors().contains(setting)) {
                setParticleColor(player,null,setting,state,false);
                setTxT.append(CUtl.color.getBadge((String) player.getPData().getDEST().getSetting(setting)));
            }
            // if bool, boolean set
            if (Setting.bool().contains(setting)) {
                player.getPData().getDEST().setSetting(setting,bool);
                setTxT.append(CUtl.toggleTxT(bool));
            }
            // message generator
            CTxT msg = CUtl.tag();
            // particle boolean message
            if (Setting.particles().contains(setting)) {
                msg.append(LANG.msg("set.toggle",LANG.get("particle",LANG.get(setting.toString()).color(CUtl.s())),setTxT));
            }
            // boolean message
            else if (Setting.bool().contains(setting)) {
                msg.append(LANG.msg("set.toggle",LANG.get(setting.toString()).color(CUtl.s()),setTxT));
            }
            else {
                msg.append(LANG.msg("set",LANG.get(setting.toString()).color(CUtl.s()),setTxT));
            }

            if (Return) UI(player, msg);
            else player.sendMessage(msg);
        }
        /**
         * checks if a setting can be reset by comparing the current state to the config state
         */
        public static boolean canBeReset(DPlayer player, Setting type) {
            boolean output = false;
            if (type.equals(Setting.none)) return false;
            if (player.getPData().getDEST().getSetting(type) != getConfig(type)) output = true;
            if (type.equals(Setting.autoclear))
                if ((int)player.getPData().getDEST().getSetting(Setting.autoclear_rad) != (int)getConfig(Setting.autoclear_rad)) output = true;
            if (type.equals(Setting.features__track))
                if (!player.getPData().getDEST().getSetting(Setting.features__track_request_mode).equals(getConfig(Setting.features__track_request_mode))) output = true;
            if (Setting.colors().contains(Setting.get(type+"_color")))
                if (!player.getPData().getDEST().getSetting(Setting.get(type+"_color")).equals(getConfig(Setting.get(type+"_color")))) output = true;
            return output;
        }
        /**
         * creates an X button for resetting a setting, only enabled if the setting can be reset
         * @param setting setting for the button
         * @return the CTxT with the button
         */
        public static CTxT resetBtn(DPlayer player, Setting setting) {
            CTxT msg = new CTxT(Assets.symbols.x).wrapper().color(DColors.DISABLED);
            if (canBeReset(player,setting)) {
                msg.color(DColors.RESET).click(ClickAction.of(ClickActions.RUN_COMMAND, "/jjcoor dest settings reset-r " + setting))
                        .hover(HoverAction.of(CUtl.LANG.hover("reset.settings",
                                CUtl.LANG.hover("reset.fill").color(DColors.RESET),
                                LANG.get(setting.toString()).color(CUtl.s()))));
            }
            return msg;
        }
        /**
         * creates the editing buttons for each setting entry
         * @param setting the setting for the buttons
         * @return the CTxT with the button
         */
        public static CTxT getButtons(DPlayer player, Setting setting) {
            boolean state = (boolean) player.getPData().getDEST().getSetting(setting);
            CTxT button = new CTxT("");
            if (setting.equals(Setting.none)) return button;
            // if boolean setting add the toggle button
            if (Setting.bool().contains(setting)) button.append(CUtl.toggleBtn(state,"/jjcoor dest settings set-r "+setting+" ")).append(" ");
            // autoclear
            if (setting.equals(Setting.autoclear)) {
                // get int values of the doubles in the PlayerData files to look better
                button.append(new CTxT(String.valueOf((int) player.getPData().getDEST().getSetting(Setting.get(setting+"_rad")))).wrapper()
                        .color(CUtl.toggleColor(state)).click(ClickAction.of(ClickActions.SUGGEST_COMMAND,"/jjcoor dest settings set-r "+setting+"_rad "))
                        .hover(HoverAction.of(LANG.get(Setting.autoclear_rad+".ui").color(CUtl.toggleColor(state)).append("\n")
                                .append(LANG.hover("set.custom",LANG.get(Setting.autoclear_rad.toString()))).append("\n")
                                .append(LANG.get(setting+"_rad.hover").color(DColors.DESCRIPTION)))));
            }
            // track mode
            if (setting.equals(Setting.features__track)) {
                Setting type = Setting.features__track_request_mode;
                TrackingRequestMode mode = Enums.get(player.getPData().getDEST().getSetting(type),TrackingRequestMode.class);
                TrackingRequestMode nextMode = Enums.next(mode,TrackingRequestMode.class);
                button.append(new CTxT(mode.getSymbol()).wrapper().color(CUtl.s())
                        .click(ClickAction.of(ClickActions.RUN_COMMAND,"/jjcoor dest settings set-r "+type+" "+nextMode))
                        .hover(HoverAction.of(LANG.get(type+".ui").color(CUtl.s()).append(" - ").append(LANG.get(type+"."+mode)).append("\n")
                                .append(LANG.get(type+"."+mode+".info").color(DColors.DESCRIPTION)).append("\n\n")
                                .append(LANG.hover("set",LANG.get(type.toString()),LANG.get(type+"."+nextMode).color(CUtl.s()))))));
            }
            // particles
            if (Setting.particles().contains(setting)) {
                String color = (String) player.getPData().getDEST().getSetting(Setting.get(setting+"_color"));
                button.append(new CTxT(Assets.symbols.pencil).wrapper().color(color)
                        .click(ClickAction.of(ClickActions.RUN_COMMAND,"/jjcoor dest settings colorui "+setting+"_color "+ DHud.preset.DEFAULT_UI_SETTINGS))
                        .hover(HoverAction.of(LANG.hover("set.color",LANG.get(setting.toString()).color(color)))));
            }
            return button;
        }
        /**
         * the color UI for particle color
         * @param UISettings the UI settings
         * @param setting the particle color to edit
         */
        public static void colorUI(DPlayer player, String UISettings, Setting setting) {
            if (player.openSettings("navigation")) return;
            // return if not a color setting
            if (!Setting.colors().contains(setting)) return;
            String currentColor = (String) player.getPData().getDEST().getSetting(setting);
            // get the current color
            CTxT msg = new CTxT(""), line = new CTxT("\n                               ").strikethrough(true);
            msg.append(" ").append(LANG.ui("particle_color",
                            // get the base particle color name by removing _color
                            LANG.get(setting.toString().replace("_color","")+".ui")).color(currentColor))
                    .append(line).append("\n")
                    .append(DHud.preset.colorEditor(currentColor,UISettings, DHud.preset.Type.dest,setting.toString(),"/jjcoor dest settings colorui "+setting+" %s"))
                    .append("\n\n           ").append(CUtl.CButton.back("/jjcoor dest settings")).append(line);
            player.sendMessage(msg);
        }
        /**
         * sets the particle color
         * @param UISettings the UI settings if returning to color UI
         * @param type the particle color to change
         * @param color the color to set to
         * @param Return return to color UI
         */
        public static void setParticleColor(DPlayer player, String UISettings, Setting type, String color, boolean Return) {
            // format color
            color = CUtl.color.colorHandler(player,color,(String)player.getPData().getDEST().getSetting(type));
            player.getPData().getDEST().setSetting(type,color);
            if (Return) colorUI(player,UISettings,type);
        }

        /**
         * the main UI for destination settings
         * @param aboveTxT the TxT to show above the UI
         */
        public static void UI(DPlayer player, CTxT aboveTxT) {
            if (player.openSettings("navigation")) return;
            CTxT msg = new CTxT(""), line = new CTxT("\n                                ").strikethrough(true);
            if (aboveTxT != null) msg.append(aboveTxT).append("\n");
            msg.append(" ").append(LANG.ui().color(Assets.mainColors.setting)).append(line).append("\n");
            //DEST
            msg.append(" ").append(LANG.ui("category.destination").color(CUtl.p())).append(":\n  ");
            msg     //AUTOCLEAR
                    .append(resetBtn(player, Setting.autoclear)).append(" ")
                    .append(LANG.get(Setting.autoclear.toString()).hover(HoverAction.of(LANG.get(Setting.autoclear.toString()).append("\n")
                                    .append(LANG.get(Setting.autoclear+".info").color(DColors.DESCRIPTION)).append("\n")
                                    .append(LANG.get(Setting.autoclear+".info.2").color(DColors.DESCRIPTION).italic(true)).append("\n")
                                    .append(LANG.get(Setting.autoclear_rad+".ui")).append("\n")
                                    .append(LANG.get(Setting.autoclear_rad+".info").color(DColors.DESCRIPTION)))))
                    .append(": ").append(getButtons(player, Setting.autoclear)).append("\n  ");
            msg     //AUTOCONVERT
                    .append(resetBtn(player, Setting.autoconvert)).append(" ")
                    .append(LANG.get(Setting.autoconvert.toString()).hover(HoverAction.of(LANG.get(Setting.autoconvert.toString()).append("\n")
                            .append(LANG.get(Setting.autoconvert+".info").color(DColors.DESCRIPTION)).append("\n ")
                            .append(LANG.get(Setting.autoconvert+".info.2").color(DColors.DESCRIPTION)))))
                    .append(": ").append(getButtons(player, Setting.autoconvert)).append("\n  ");
            msg     //YLEVEL
                    .append(resetBtn(player, Setting.ylevel)).append(" ")
                    .append(LANG.get(Setting.ylevel+".ui").hover(HoverAction.of(LANG.get(Setting.ylevel+".ui").append("\n")
                            .append(LANG.get(Setting.autoconvert+".info",
                                    LANG.get(Setting.autoconvert+".info_2").color(CUtl.s()),
                                    LANG.get(Setting.autoconvert+".info_2").color(CUtl.s())).color(DColors.DESCRIPTION)))))
                    .append(": ").append(getButtons(player, Setting.ylevel)).append("\n ");
            //PARTICLES
            msg.append(LANG.ui("category.particles").color(CUtl.p())).append(":\n  ");
            msg     //DESTINATION
                    .append(resetBtn(player, Setting.particles__dest)).append(" ")
                    .append(LANG.get(Setting.particles__dest+".ui").hover(HoverAction.of(LANG.get(Setting.particles__dest+".ui").append("\n")
                            .append(LANG.get(Setting.particles__dest+".info").color(DColors.DESCRIPTION)))))
                    .append(": ").append(getButtons(player, Setting.particles__dest)).append("\n  ");
            msg     //LINE
                    .append(resetBtn(player, Setting.particles__line)).append(" ")
                    .append(LANG.get(Setting.particles__line+".ui").hover(HoverAction.of(LANG.get(Setting.particles__line+".ui").append("\n")
                            .append(LANG.get(Setting.particles__line+".info").color(DColors.DESCRIPTION)))))
                    .append(": ").append(getButtons(player, Setting.particles__line)).append("\n  ");
            msg     //TRACK
                    .append(resetBtn(player, Setting.particles__tracking)).append(" ")
                    .append(LANG.get(Setting.particles__tracking+".ui").hover(HoverAction.of(LANG.get(Setting.particles__tracking+".ui").append("\n")
                            .append(LANG.get(Setting.particles__tracking+".info").color(DColors.DESCRIPTION)))))
                    .append(": ").append(getButtons(player, Setting.particles__tracking)).append("\n ");
            // only show if needed
            if (FileData.getConfig().getSocial().getEnabled() || FileData.getConfig().getDestination().getLastDeath().getSaving()) {
                //FEATURES
                msg.append(LANG.ui("category.features").color(CUtl.p())).append(":\n  ");
                if (FileData.getConfig().getSocial().getEnabled()) {
                    msg     //SEND
                            .append(resetBtn(player, Setting.features__send)).append(" ")
                            .append(LANG.get(Setting.features__send+".ui").hover(HoverAction.of(LANG.get(Setting.features__send+".ui").append("\n")
                                    .append(LANG.get(Setting.features__send+".info").color(DColors.DESCRIPTION)))))
                            .append(": ").append(getButtons(player, Setting.features__send)).append("\n  ");
                    msg     //TRACK
                            .append(resetBtn(player, Setting.features__track)).append(" ")
                            .append(LANG.get(Setting.features__track+".ui").hover(HoverAction.of(LANG.get(Setting.features__track+".ui").append("\n")
                                    .append(LANG.get(Setting.features__track+".info").color(DColors.DESCRIPTION)).append("\n")
                                    .append(LANG.get(Setting.features__track_request_mode+".ui")).append("\n")
                                    .append(LANG.get(Setting.features__track_request_mode+".info").color(DColors.DESCRIPTION)))))
                            .append(": ").append(getButtons(player, Setting.features__track)).append("\n  ");
                }
                if (FileData.getConfig().getDestination().getLastDeath().getSaving()) {
                    msg     //LASTDEATH
                            .append(resetBtn(player, Setting.features__lastdeath)).append(" ")
                            .append(LANG.get(Setting.features__lastdeath.toString()).hover(HoverAction.of(LANG.get(Setting.features__lastdeath.toString()).append("\n")
                                    .append(LANG.get(Setting.features__lastdeath+".info").color(DColors.DESCRIPTION)))))
                            .append(": ").append(getButtons(player, Setting.features__lastdeath)).append("\n ");
                }
            }
            CTxT reset = CUtl.LANG.btn("reset").wrapper().color(DColors.DISABLED);
            boolean resetOn = false;
            // see if a setting can be reset, then flip the switch
            for (Setting t: Setting.base()) {
                // if reset is on quit the loop
                if (resetOn) break;
                // if lastdeath is off in the config, skip
                if (!FileData.getConfig().getDestination().getLastDeath().getSaving() && t.equals(Setting.features__lastdeath)) continue;
                // if social is off in the config, skip
                if (!FileData.getConfig().getSocial().getEnabled() && (t.equals(Setting.features__send) || t.equals(Setting.features__track))) continue;
                resetOn = canBeReset(player,t);
            }
            if (resetOn) reset.color(DColors.RESET).click(ClickAction.of(ClickActions.RUN_COMMAND,"/jjcoor dest settings reset-r all"))
                    .hover(HoverAction.of(CUtl.LANG.hover("reset.settings",CUtl.LANG.hover("reset.fill").color(DColors.RESET),CUtl.LANG.btn("all").color(CUtl.s()))));
            // bottom row
            msg.append("\n     ").append(reset).append("  ").append(CUtl.CButton.back("/jjcoor dest")).append(line);
            player.sendMessage(msg);
        }
    }

    public static CTxT BUTTON = LANG.btn().wrapper().color(Assets.mainColors.dest)
            .click(ClickAction.of(ClickActions.RUN_COMMAND,"/jjcoor dest"))
            .hover(HoverAction.of(new CTxT(Assets.cmdUsage.dest).color(Assets.mainColors.dest).append("\n").append(LANG.hover())));

    /**
     * main chatUI for the destination
     */
    public static void UI(DPlayer player) {
        if (player.openSettings("dest")) return;
        CTxT msg = new CTxT(" "), line = new CTxT("\n                                  ").strikethrough(true);
        msg.append(LANG.ui("commands").color(Assets.mainColors.dest)).append(line).append("\n ");
        // lmao this is a mess but is it the best way to do it? dunno
        boolean line1Free = false;
        boolean line2Free = !Helper.checkEnabled(player).lastdeath();
        boolean sendThird = Helper.checkEnabled(player).send();
        //SAVED + ADD
        if (Helper.checkEnabled(player).saving() || Helper.checkEnabled(player).global()) {
            // if saving is on saving button
            if (Helper.checkEnabled(player).saving()) {
                msg.append(saved.BUTTON).append(saved.ADD_BUTTON);
            }
            // if not and global is on global button
            else if (Helper.checkEnabled(player).global()) {
                msg.append(saved.GLOBAL_BUTTON).append("  ");
            }

            if (!line2Free) msg.append("        ");
            else msg.append("  ");
        } else line1Free = true;
        //SET + CLEAR
        msg.append(dest.SET_BUTTON()).append(dest.CLEAR_BUTTON(player));
        if (line1Free) msg.append(" ");
        else msg.append("\n\n ");
        //LASTDEATH
        if (Helper.checkEnabled(player).lastdeath()) {
            msg.append(lastdeath.BUTTON);
            if (line1Free) {
                line1Free = false;
                line2Free = true;
                msg.append("\n\n ");
            } else msg.append("  ");
        }
        //SETTINGS
        msg.append(settings.BUTTON);
        if (line1Free) {
            msg.append("\n\n ");
        } else if (line2Free) msg.append("  ");
        else msg.append("\n\n ");
        //SEND
        if (Helper.checkEnabled(player).send()) {
            msg.append(social.send.BUTTON);
            if (line2Free && !line1Free) {
                msg.append("\n\n ");
                line2Free = false;
                sendThird = false;
            } else msg.append(" ");
        }
        //TRACK
        if (Helper.checkEnabled(player).track()) {
            msg.append(social.track.BUTTON(social.track.hasTargetEntry(player)));
            if (line2Free && !line1Free) {
                msg.append("\n\n ");
            } else if (line2Free) {
                if (Helper.checkEnabled(player).send()) msg.append(" ");
                else msg.append("   ");
            } else if (sendThird) {
                msg.append(" ");
            } else msg.append("   ");
        }
        //back
        msg.append(CUtl.CButton.back("/jjcoor")).append(line);
        player.sendMessage(msg);
    }
}