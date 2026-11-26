package pylogic;

import arc.Core;
import arc.Events;
import mindustry.content.Blocks;
import mindustry.game.EventType.*;
import mindustry.mod.Mod;
import mindustry.content.TechTree;
import mindustry.content.TechTree.TechNode;
import mindustry.content.Items;
import mindustry.type.ItemStack;
import pylogic.ui.PyConsoleDialog;

/** Главный класс мода PyLogic. */
public class PyLogicMod extends Mod{
    public static PyConsoleBlock pyConsole;
    /** Пробовать Jython (нужен jython-standalone.jar в папке данных mods/pylogic/); иначе встроенный MiniPy. */
    public static boolean useJython = false;
    private static PyConsoleDialog dialog;

    public PyLogicMod(){
        Events.on(ClientLoadEvent.class, e -> { useJython = Core.settings.getBool("pylogic-jython", false); });
        Events.on(ContentInitEvent.class, e -> attachResearch());
    }

    public static PyConsoleDialog dialog(){
        if(dialog == null) dialog = new PyConsoleDialog();
        return dialog;
    }

    @Override public void loadContent(){
        pyConsole = new PyConsoleBlock("py-console");
    }

    /** Исследование: ветка после микропроцессора. */
    private void attachResearch(){
        try{
            TechNode parent = TechTree.all.find(n -> n.content == Blocks.microProcessor);
            if(parent != null && TechTree.all.find(n -> n.content == pyConsole) == null)
                new TechNode(parent, pyConsole, ItemStack.with(Items.copper, 300, Items.lead, 200, Items.graphite, 100, Items.silicon, 100));
        }catch(Throwable t){
            arc.util.Log.err("PyLogic: cannot attach research node", t);
        }
    }
}
