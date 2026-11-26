package pylogic;

import arc.math.Mathf;
import arc.struct.Seq;
import arc.util.Log;
import mindustry.Vars;
import mindustry.ai.types.LogicAI;
import mindustry.content.Blocks;
import mindustry.ctype.Content;
import mindustry.entities.Units;
import mindustry.game.Team;
import mindustry.gen.*;
import mindustry.logic.LAccess;
import mindustry.logic.LUnitControl;
import mindustry.type.*;
import mindustry.world.Block;
import mindustry.world.blocks.logic.LogicDisplay;
import mindustry.world.blocks.logic.MemoryBlock;
import mindustry.world.blocks.logic.MessageBlock;
import pylogic.PyConsoleBlock.PyBuild;
import pylogic.py.*;
import pylogic.py.MiniPy.Module;

import java.util.*;

/** Python API: все функции и константы, видимые из кода консоли. */
public class PyApi{
    final PyBuild b;
    public PyApi(PyBuild b){ this.b = b; }

    static double n(Object o){ return MiniPy.num(o); }
    static int i(Object o){ return (int)MiniPy.num(o); }

    /** Строит словарь глобальных имён (функции + модули Items/Liquids/UnitTypes). */
    public Map<String, Object> globals(){
        Map<String, Object> g = new LinkedHashMap<>();
        g.put("Items", contentModule(Vars.content.items()));
        g.put("Liquids", contentModule(Vars.content.liquids()));
        g.put("UnitTypes", contentModule(Vars.content.units()));
        g.put("Blocks", contentModule(Vars.content.blocks()));
        g.put("state", b.state);

        g.put("print", (PyFn)a -> {
            StringBuilder sb = new StringBuilder();
            for(int k = 0; k < a.length; k++){ if(k > 0) sb.append(' '); sb.append(MiniPy.str(a[k])); }
            b.log(sb.toString());
            if(b.printBuf.length() < 1000) b.printBuf.append(sb).append('\n');
            return null;
        });
        g.put("log", (PyFn)a -> { StringBuilder sb = new StringBuilder(); for(Object o : a) sb.append(MiniPy.str(o)).append(' '); b.log(sb.toString().trim()); return null; });
        g.put("print_flush", (PyFn)a -> {
            Building t = bld(a[0]);
            if(t instanceof MessageBlock.MessageBuild){
                MessageBlock.MessageBuild mb = (MessageBlock.MessageBuild)t;
                mb.message.setLength(0);
                String s = b.printBuf.toString();
                mb.message.append(s.length() > 400 ? s.substring(0, 400) : s);
            }
            b.printBuf.setLength(0);
            return null;
        });

        g.put("sensor", (PyFn)a -> sensor(a[0], a[1]));
        g.put("control", (PyFn)a -> {
            Building t = bld(a[0]);
            String p = MiniPy.str(a[1]);
            if(!(p.equals("enabled") || p.equals("shoot") || p.equals("config") || p.equals("color"))) throw new PyError(0, "control: unsupported property " + p);
            t.control(LAccess.valueOf(p), a.length > 2 ? n(a[2]) : 0, a.length > 3 ? n(a[3]) : 0, a.length > 4 ? n(a[4]) : 0, a.length > 5 ? n(a[5]) : 0);
            return null;
        });
        g.put("shoot", (PyFn)a -> {
            Building t = bld(a[0]);
            boolean on = a.length < 4 || MiniPy.truthy(a[3]);
            t.control(LAccess.shoot, n(a[1]), n(a[2]), on ? 1 : 0, 0);
            return null;
        });
        g.put("configure", (PyFn)a -> {
            Building t = bld(a[0]);
            Object v = a[1];
            if(v instanceof Double) v = (int)((Double)v).doubleValue();
            if(v instanceof Item || v instanceof Liquid || v instanceof Integer || v instanceof Boolean || v instanceof Block || v instanceof UnitType) t.configure(v);
            else throw new PyError(0, "configure: unsupported value");
            return null;
        });
        g.put("link", (PyFn)a -> { int k = i(a[0]); return k >= 0 && k < b.links.size ? b.links.get(k) : null; });
        g.put("getlink", (PyFn)a -> { int k = b.linkNames.indexOf(MiniPy.str(a[0]), false); return k >= 0 ? b.links.get(k) : null; });

        g.put("read", (PyFn)a -> {
            Building t = bld(a[0]);
            if(t instanceof MemoryBlock.MemoryBuild){
                double[] m = ((MemoryBlock.MemoryBuild)t).memory; int k = i(a[1]);
                return k >= 0 && k < m.length ? m[k] : 0.0;
            }
            throw new PyError(0, "read: not a memory cell/bank");
        });
        g.put("write", (PyFn)a -> {
            Building t = bld(a[0]);
            if(t instanceof MemoryBlock.MemoryBuild){
                double[] m = ((MemoryBlock.MemoryBuild)t).memory; int k = i(a[1]);
                if(k >= 0 && k < m.length) m[k] = n(a[2]);
                return null;
            }
            throw new PyError(0, "write: not a memory cell/bank");
        });

        // ---- дисплей ----
        g.put("draw_clear", (PyFn)a -> cmd(LogicDisplay.commandClear, n(a[0]), n(a[1]), n(a[2]), 0, 0, 0));
        g.put("draw_color", (PyFn)a -> cmd(LogicDisplay.commandColor, n(a[0]), n(a[1]), n(a[2]), a.length > 3 ? n(a[3]) : 255, 0, 0));
        g.put("draw_stroke", (PyFn)a -> cmd(LogicDisplay.commandStroke, n(a[0]), 0, 0, 0, 0, 0));
        g.put("draw_rect", (PyFn)a -> cmd(LogicDisplay.commandRect, n(a[0]), n(a[1]), n(a[2]), n(a[3]), 0, 0));
        g.put("draw_line", (PyFn)a -> cmd(LogicDisplay.commandLine, n(a[0]), n(a[1]), n(a[2]), n(a[3]), 0, 0));
        g.put("draw_circle", (PyFn)a -> cmd(LogicDisplay.commandPoly, n(a[0]), n(a[1]), 40, n(a[2]), 0, 0));
        g.put("draw_text", (PyFn)a -> { b.log("draw_text: display has no text command in this game version; use print()/print_flush(message)"); return null; });
        g.put("draw_flush", (PyFn)a -> {
            Building t = bld(a[0]);
            if(t instanceof LogicDisplay.LogicDisplayBuild){
                LogicDisplay.LogicDisplayBuild d = (LogicDisplay.LogicDisplayBuild)t;
                for(long c : b.drawBuf) if(d.commands.size < LogicDisplay.maxDisplayBuffer) d.commands.addLast(c);
            }else throw new PyError(0, "draw_flush: not a display");
            b.drawBuf.clear();
            return null;
        });

        // ---- юниты ----
        g.put("unit_bind", (PyFn)a -> {
            if(!(a[0] instanceof UnitType)) throw new PyError(0, "unit_bind: UnitTypes.xxx expected");
            UnitType type = (UnitType)a[0];
            Seq<Unit> found = new Seq<>();
            Groups.unit.each(u -> { if(u.team == b.team && u.type == type && u.isValid() && !u.isPlayer()) found.add(u); });
            b.bound = found.isEmpty() ? null : found.get(b.unitIdx++ % found.size);
            return b.bound;
        });
        g.put("unit_move", (PyFn)a -> {
            Unit u = b.bound;
            if(u == null || !u.isValid() || !u.type.logicControllable) return null;
            if(!(u.controller() instanceof LogicAI)) u.controller(new LogicAI());
            LogicAI ai = (LogicAI)u.controller();
            ai.control = LUnitControl.move;
            ai.moveX = (float)n(a[0]) * Vars.tilesize;
            ai.moveY = (float)n(a[1]) * Vars.tilesize;
            ai.controlTimer = LogicAI.logicControlTimeout;
            return null;
        });
        g.put("unit_radar", (PyFn)a -> {
            float range = (a.length > 0 ? (float)n(a[0]) : 20f) * Vars.tilesize;
            return Units.closestEnemy(b.team, b.x, b.y, range, u -> true);
        });
        g.put("unit_locate", (PyFn)a -> {
            String kind = MiniPy.str(a[0]);
            List<Object> r = new ArrayList<>();
            Teamc t = null;
            if(kind.equals("core")){ Building c = b.team.core(); t = c; }
            else if(kind.equals("enemy")) t = Units.closestEnemy(b.team, b.x, b.y, 1e6f, u -> true);
            else if(kind.equals("ally")) t = Units.closest(b.team, b.x, b.y, 1e6f, u -> u != b.bound);
            else throw new PyError(0, "unit_locate: kind must be core/enemy/ally");
            r.add(t != null); r.add(t == null ? 0.0 : (double)(t.x() / Vars.tilesize)); r.add(t == null ? 0.0 : (double)(t.y() / Vars.tilesize));
            return r;
        });
        return g;
    }

    /** Модуль Items/Liquids...: имена с '-' доступны как snake_case и camelCase. */
    static Module contentModule(Seq<? extends Content> list){
        Module m = new Module();
        for(Content c : list){
            if(c instanceof mindustry.ctype.UnlockableContent){
                String nm = ((mindustry.ctype.UnlockableContent)c).name;
                m.put(nm.replace('-', '_'), c);
                StringBuilder sb = new StringBuilder(); boolean up = false;
                for(char ch : nm.toCharArray()){ if(ch == '-') up = true; else{ sb.append(up ? Character.toUpperCase(ch) : ch); up = false; } }
                m.put(sb.toString(), c);
            }
        }
        return m;
    }

    Object cmd(int type, double x, double y, double p1, double p2, double p3, double p4){
        if(b.drawBuf.size() < 2048) b.drawBuf.add(DisplayCmd.get(type, pack((int)x), pack((int)y), pack((int)p1), pack((int)p2), pack((int)p3), pack((int)p4)));
        return null;
    }
    static int pack(int v){ return (Math.abs(v) & 0b0111111111) | (v < 0 ? 0b1000000000 : 0); }

    /** Проверка доступа: только свои постройки в радиусе действия. */
    Building bld(Object o){
        if(!(o instanceof Building)) throw new PyError(0, "building expected (got " + MiniPy.str(o) + ")");
        Building t = (Building)o;
        if(!t.isValid()) throw new PyError(0, "building is not valid");
        if(t != b && (t.team != b.team || !b.within(t, PyConsoleBlock.RANGE))) throw new PyError(0, "building out of range or other team");
        return t;
    }

    Object sensor(Object o, Object prop){
        if(o instanceof Unit){
            Unit u = (Unit)o;
            String p = MiniPy.str(prop);
            switch(p){
                case "x": return (double)u.tileX();
                case "y": return (double)u.tileY();
                case "health": return (double)u.health;
                case "maxHealth": return (double)u.maxHealth;
                case "dead": return u.dead();
                case "team": return u.team.name;
                default: throw new PyError(0, "sensor(unit): unknown property " + p);
            }
        }
        Building t = bld(o);
        if(prop instanceof Item) return (double)(t.items == null ? 0 : t.items.get((Item)prop));
        if(prop instanceof Liquid) return (double)(t.liquids == null ? 0 : t.liquids.get((Liquid)prop));
        String p = MiniPy.str(prop);
        switch(p){
            case "items": p = "totalItems"; break;
            case "liquids": p = "totalLiquids"; break;
            case "power": return (double)(t.power == null ? 0 : t.power.status);
            case "enabled": return t.enabled;
            case "name": return t.block.name;
            default: break;
        }
        LAccess acc;
        try{ acc = LAccess.valueOf(p); }catch(IllegalArgumentException ex){ throw new PyError(0, "sensor: unknown property " + p); }
        return t.sense(acc);
    }
}
