package pylogic.ui;

import arc.Core;
import java.util.*;

/** Справка по API (используется в панели справки и автодополнении). Поля: имя, сигнатура, описание en, описание ru. */
public class PyDocs{
    public static final String[][] ENTRIES = {
        {"time", "time", "Seconds of game time", "Игровое время в секундах"},
        {"tick", "tick", "Game ticks (float)", "Игровые тики"},
        {"counter", "counter", "Number of completed loop cycles", "Число выполненных циклов"},
        {"this", "this", "This console building", "Сам блок консоли"},
        {"x", "x", "Tile X of this block", "Координата X блока (тайлы)"},
        {"y", "y", "Tile Y of this block", "Координата Y блока (тайлы)"},
        {"team", "team", "Team name", "Название команды"},
        {"enabled", "enabled", "Whether this block is enabled", "Включён ли блок"},
        {"state", "state", "Persistent dict saved with the map", "Словарь, сохраняемый вместе с картой"},
        {"links", "links", "List of linked buildings", "Список подключённых блоков"},
        {"link", "link(i)", "i-th linked building or None", "i-й подключённый блок или None"},
        {"getlink", "getlink(name)", "Linked building by name: 'cell1', 'switch1', 'display1'", "Блок по имени: 'cell1', 'switch1', 'display1'"},
        {"sensor", "sensor(block, prop)", "Read property: items, liquids, power, health, maxHealth, totalItems, itemCapacity, x, y, enabled, or an Item/Liquid", "Чтение свойства: items, liquids, power, health, maxHealth, totalItems, itemCapacity, x, y, enabled или Item/Liquid"},
        {"control", "control(block, 'enabled', v)", "Control a block (enabled/shoot/config/color)", "Управление блоком (enabled/shoot/config/color)"},
        {"shoot", "shoot(turret, x, y, on)", "Aim and fire a turret at tile x,y", "Навести турель на x,y и стрелять"},
        {"configure", "configure(block, value)", "Configure block (Item, Liquid, number, bool)", "Настроить блок (Item, Liquid, число, bool)"},
        {"read", "read(cell, i)", "Read memory cell/bank", "Читать ячейку памяти"},
        {"write", "write(cell, i, v)", "Write memory cell/bank", "Писать в ячейку памяти"},
        {"print", "print(...)", "Print to console and print buffer", "Вывод в консоль и буфер сообщения"},
        {"log", "log(...)", "Print to console only", "Вывод только в консоль"},
        {"print_flush", "print_flush(message)", "Send buffer to a message block", "Отправить буфер в блок сообщения"},
        {"draw_clear", "draw_clear(r,g,b)", "Clear display buffer", "Очистить дисплей"},
        {"draw_color", "draw_color(r,g,b,a)", "Set draw color 0-255", "Цвет 0-255"},
        {"draw_stroke", "draw_stroke(w)", "Set line width", "Толщина линии"},
        {"draw_rect", "draw_rect(x,y,w,h)", "Filled rectangle", "Закрашенный прямоугольник"},
        {"draw_line", "draw_line(x1,y1,x2,y2)", "Line", "Линия"},
        {"draw_circle", "draw_circle(x,y,r)", "Filled circle", "Круг"},
        {"draw_text", "draw_text(x,y,s)", "Not supported by display in this version", "Не поддерживается дисплеем в этой версии"},
        {"draw_flush", "draw_flush(display)", "Send draw buffer to display", "Отправить рисунок на дисплей"},
        {"unit_bind", "unit_bind(UnitTypes.x)", "Bind next unit of type", "Привязать юнит типа"},
        {"unit_move", "unit_move(x, y)", "Move bound unit", "Двигать юнит"},
        {"unit_radar", "unit_radar(range)", "Nearest enemy unit in tiles", "Ближайший враг в радиусе (тайлы)"},
        {"unit_locate", "unit_locate(kind)", "[found, x, y] for 'core'/'enemy'/'ally'", "[найден, x, y] для 'core'/'enemy'/'ally'"},
        {"Items", "Items.copper", "All items (snake_case)", "Все предметы"},
        {"Liquids", "Liquids.water", "All liquids", "Все жидкости"},
        {"UnitTypes", "UnitTypes.flare", "All unit types", "Все типы юнитов"},
        {"math", "math.sin/cos/sqrt/floor/ceil/pi", "math module", "модуль math"},
        {"random", "random.random()/randint(a,b)", "random module", "модуль random"},
        {"setup", "def setup():", "Runs once on Apply", "Один раз при запуске"},
        {"loop", "def loop():", "Runs every cycle", "Каждый цикл"},
        {"range", "range(n)", "", ""}, {"len", "len(x)", "", ""}, {"min", "min(a,b)", "", ""}, {"max", "max(a,b)", "", ""},
        {"abs", "abs(x)", "", ""}, {"int", "int(x)", "", ""}, {"float", "float(x)", "", ""}, {"str", "str(x)", "", ""}
    };

    public static boolean has(String n){
        for(String[] e : ENTRIES) if(e[0].equals(n)) return true;
        return false;
    }

    public static List<String> complete(String prefix){
        List<String> r = new ArrayList<>();
        if(prefix.isEmpty()) return r;
        for(String[] e : ENTRIES) if(e[0].startsWith(prefix) && !e[0].equals(prefix)) r.add(e[0]);
        for(String k : new String[]{"if","elif","else","while","for","def","return","break","continue","import","and","or","not","True","False","None"})
            if(k.startsWith(prefix) && !k.equals(prefix)) r.add(k);
        return r;
    }

    public static String helpText(){
        boolean ru = Core.bundle != null && Core.bundle.getLocale().getLanguage().equals("ru");
        StringBuilder sb = new StringBuilder();
        for(String[] e : ENTRIES){
            String d = ru ? e[3] : e[2];
            if(d.isEmpty()) continue;
            sb.append("[#61afef]").append(e[1].replace("[", "[[")).append("[]  ").append(d.replace("[", "[[")).append('\n');
        }
        return sb.toString();
    }
}
