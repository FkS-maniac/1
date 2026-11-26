package pylogic;

import arc.Core;
import arc.graphics.Color;
import arc.math.geom.Point2;
import arc.scene.ui.layout.Table;
import arc.struct.Seq;
import arc.util.Time;
import arc.util.io.*;
import mindustry.Vars;
import mindustry.content.Items;
import mindustry.gen.*;
import mindustry.graphics.Drawf;
import mindustry.graphics.Pal;
import mindustry.type.Category;
import mindustry.ui.Styles;
import mindustry.world.Block;
import mindustry.world.meta.BlockGroup;
import pylogic.py.*;

import java.io.*;
import java.util.*;
import java.util.zip.*;

import static mindustry.Vars.tilesize;
import static mindustry.type.ItemStack.with;

/** Блок «Python-консоль»: аналог микропроцессора, программируется на Python. */
public class PyConsoleBlock extends Block{
    public static final int VERSION = 2;
    public static final float RANGE = 12f * tilesize;
    public static final int MAX_LINKS = 20, MAX_LOG = 60;
    public static final int IPT_MIN = 50, IPT_MAX = 5000, IPT_DEFAULT = 500;

    public PyConsoleBlock(String name){
        super(name);
        requirements(Category.logic, with(Items.copper, 90, Items.lead, 50, Items.graphite, 40, Items.silicon, 50));
        size = 2;
        health = 180;
        update = true;
        solid = true;
        configurable = true;
        group = BlockGroup.logic;
        schematicPriority = 5;
        // единственный тип конфигурации: сжатый byte[] (код + скорость + связи) - работает с копированием, схемами и мультиплеером
        config(byte[].class, (PyBuild b, byte[] data) -> b.unpack(data));
        configClear((PyBuild b) -> b.unpack(packData("", IPT_DEFAULT, 1, false, new Seq<>())));
    }

    /** Формат: deflate( version, flags, ipt(short), interval(short), links(short)+[dx,dy], codeLen + utf8 ). */
    public static byte[] packData(String code, int ipt, int interval, boolean run, Seq<Point2> offs){
        try{
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(new DeflaterOutputStream(bo));
            out.writeByte(VERSION);
            out.writeByte(run ? 1 : 0);
            out.writeShort(ipt);
            out.writeShort(interval);
            out.writeShort(offs.size);
            for(Point2 p : offs){ out.writeShort(p.x); out.writeShort(p.y); }
            byte[] cb = code.getBytes("UTF-8");
            out.writeInt(cb.length);
            out.write(cb);
            out.close();
            return bo.toByteArray();
        }catch(IOException e){ throw new RuntimeException(e); }
    }


    public class PyBuild extends Building{
        public String code = "";
        public int ipt = IPT_DEFAULT, interval = 1;
        public boolean running = false;
        public final Seq<Point2> offsets = new Seq<>();
        public final Seq<Building> links = new Seq<>();
        public final Seq<String> linkNames = new Seq<>();
        public final Map<String, Object> state = new LinkedHashMap<>();
        public final Seq<String> log = new Seq<>();
        public int logVersion = 0;
        public final StringBuilder printBuf = new StringBuilder();
        public final ArrayList<Long> drawBuf = new ArrayList<>();
        public Unit bound; public int unitIdx;

        PyRuntime rt; boolean needCompile = false, failed = false;
        int counter = 0; float timer = 0;

        // ---------- лог ----------
        public void log(String s){
            for(String line : s.split("\n")) log.add(line);
            while(log.size > MAX_LOG) log.remove(0);
            logVersion++;
        }
        public String logText(){
            StringBuilder sb = new StringBuilder();
            for(String s : log) sb.append(s).append('\n');
            return sb.toString();
        }

        // ---------- конфигурация ----------
        public byte[] pack(boolean run){ return packData(code, ipt, interval, run, offsets); }

        public void unpack(byte[] data){
            try{
                DataInputStream in = new DataInputStream(new InflaterInputStream(new ByteArrayInputStream(data)));
                int ver = in.readUnsignedByte();
                boolean run = in.readUnsignedByte() == 1;
                int ipt = in.readUnsignedShort(), interval = in.readUnsignedShort();
                int n = in.readUnsignedShort();
                Seq<Point2> offs = new Seq<>();
                for(int i = 0; i < n && i < MAX_LINKS; i++) offs.add(new Point2(in.readShort(), in.readShort()));
                int len = in.readInt();
                if(len < 0 || len > 4 * PySecurity.MAX_CODE) throw new IOException("code too long");
                byte[] cb = new byte[len];
                in.readFully(cb);
                String c = new String(cb, "UTF-8");
                if(c.length() > PySecurity.MAX_CODE) c = c.substring(0, PySecurity.MAX_CODE);
                this.code = c;
                this.ipt = Math.max(IPT_MIN, Math.min(IPT_MAX, ipt));
                this.interval = Math.max(1, Math.min(600, interval));
                this.offsets.clear(); this.offsets.addAll(offs);
                this.running = run;
                this.needCompile = true;
                this.failed = false;
            }catch(IOException e){
                log("config error: " + e.getMessage());
            }
        }

        @Override public Object config(){ return pack(running); }

        @Override public byte version(){ return 1; }

        // ---------- сохранение ----------
        @Override public void write(Writes w){
            super.write(w);
            w.b(VERSION);
            w.bool(running);
            w.s(ipt); w.s(interval);
            w.str(code);
            w.s(offsets.size);
            for(Point2 p : offsets) w.i(Point2.pack(p.x, p.y));
            w.i(counter);
            w.s(state.size());
            for(Map.Entry<String, Object> e : state.entrySet()){
                w.str(e.getKey());
                Object v = e.getValue();
                if(v instanceof Number){ w.b(1); w.d(((Number)v).doubleValue()); }
                else if(v instanceof Boolean){ w.b(2); w.bool((Boolean)v); }
                else if(v instanceof String){ w.b(3); w.str((String)v); }
                else if(v == null){ w.b(0); }
                else{ w.b(3); w.str(MiniPy.str(v)); }
            }
        }

        @Override public void read(Reads r, byte revision){
            super.read(r, revision);
            int ver = r.b();
            running = r.bool();
            ipt = Math.max(IPT_MIN, Math.min(IPT_MAX, r.us()));
            interval = Math.max(1, r.us());
            code = r.str();
            if(code == null) code = "";
            int n = r.us();
            offsets.clear();
            for(int i = 0; i < n; i++){ int pk = r.i(); if(i < MAX_LINKS) offsets.add(Point2.unpack(pk)); }
            counter = ver >= 2 ? r.i() : 0;
            int sn = r.us();
            state.clear();
            for(int i = 0; i < sn; i++){
                String k = r.str(); int t = r.b();
                Object v = t == 1 ? (Object)r.d() : t == 2 ? (Object)r.bool() : t == 3 ? r.str() : null;
                state.put(k, v);
            }
            needCompile = true;
        }

        // ---------- выполнение ----------
        void resolveLinks(){
            links.clear(); linkNames.clear();
            Map<String, Integer> counts = new HashMap<>();
            for(Point2 p : offsets){
                Building o = Vars.world.build(tile.x + p.x, tile.y + p.y);
                if(o == null || !o.isValid() || o.team != team || o == this) continue;
                String base = o.block.name;
                base = base.substring(base.lastIndexOf('-') + 1);
                int c = counts.merge(base, 1, Integer::sum);
                links.add(o); linkNames.add(base + c);
            }
        }

        void compile(){
            needCompile = false; failed = false; rt = null; counter = 0;
            if(!running) return;
            try{
                log.clear();
                java.io.File jar = Vars.dataDirectory.child("mods").child("pylogic").child("jython-standalone.jar").file();
                rt = PyRuntimeFactory.create(PyLogicMod.useJython, jar);
                log("[runtime] " + rt.name() + (PyRuntimeFactory.lastInfo.isEmpty() ? "" : " - " + PyRuntimeFactory.lastInfo));
                resolveLinks();
                Map<String, Object> g = new PyApi(this).globals();
                g.put("this", this);
                rt.load(code, g, ipt * 4);
                updateVars();
                rt.setup(ipt * 4);
                log("[ok] program started");
            }catch(PyError e){ fail(e.toString()); }
            catch(Throwable t){ fail(String.valueOf(t)); }
        }

        void fail(String msg){
            failed = true;
            log("[error] " + msg);
        }

        void updateVars(){
            rt.set("time", (double)(Time.time / 60f));
            rt.set("tick", (double)Time.time);
            rt.set("counter", (double)counter);
            rt.set("x", (double)tile.x);
            rt.set("y", (double)tile.y);
            rt.set("team", team.name);
            rt.set("enabled", enabled);
            List<Object> l = new ArrayList<>();
            for(Building o : links) l.add(o);
            rt.set("links", l);
        }

        @Override public void updateTile(){
            if(Vars.net.client()) return; // логика выполняется на сервере/хосте
            if(needCompile) compile();
            if(!running || failed || rt == null || !enabled) return;
            timer += Time.delta;
            if(timer < interval) return;
            timer = 0;
            try{
                resolveLinks();
                updateVars();
                rt.cycle(ipt);
                counter++;
            }catch(PyError e){ fail(e.toString()); }
            catch(Throwable t){ fail(String.valueOf(t)); }
        }

        // ---------- интерфейс ----------
        @Override public void buildConfiguration(Table table){
            table.button(Icon.pencil, Styles.cleari, () -> {
                PyLogicMod.dialog().show(this);
                deselect();
            }).size(40);
        }

        @Override public boolean onConfigureBuildTapped(Building other){
            if(other == null || other == this) return true;
            if(other.team != team || !within(other, RANGE)) return true;
            Point2 p = new Point2(other.tile.x - tile.x, other.tile.y - tile.y);
            Point2 existing = offsets.find(q -> q.x == p.x && q.y == p.y);
            if(existing != null) offsets.remove(existing);
            else if(offsets.size < MAX_LINKS) offsets.add(p);
            configure(pack(running));
            return false;
        }

        @Override public void drawConfigure(){
            super.drawConfigure();
            Drawf.circles(x, y, RANGE, Pal.accent);
            for(Building l : links) Drawf.square(l.x, l.y, l.block.size * tilesize / 2f + 1f, Pal.place);
        }

        @Override public void draw(){
            super.draw();
            if(running && !failed) Drawf.light(x, y, 20f, Color.valueOf("4584b5"), 0.3f);
        }
    }
}
