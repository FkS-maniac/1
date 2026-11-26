package pylogic.ui;

/** Примеры программ (сгенерировано из examples/*.py). */
public class PyExamples{
    public static final String[][] ALL = {
        {"Мигание лампой / Blink lamp", """
# Blinks a lamp linked as lamp1 / Мигает лампой lamp1
def loop():
    lamp = getlink("lamp1")
    if lamp:
        on = int(time) % 2 == 0
        control(lamp, "enabled", 1 if on else 0)
"""},
        {"Турель / Turret control", """
# Shoots the nearest enemy with turret1 / Стреляет по ближайшему врагу
def loop():
    t = getlink("duo1")
    if t == None:
        return
    enemy = unit_radar(25)
    if enemy:
        shoot(t, sensor(enemy, "x"), sensor(enemy, "y"), True)
    else:
        shoot(t, x, y, False)
"""},
        {"Память / Read memory cell", """
# Reads cell1[0], adds 1 and writes back / Читает cell1[0], увеличивает и пишет обратно
def loop():
    cell = getlink("cell1")
    if cell:
        v = read(cell, 0)
        write(cell, 0, v + 1)
        print("cell[0] =", v)
        print_flush(getlink("message1"))
"""},
        {"Дисплей / Display", """
# Draws a moving square on display1 / Рисует движущийся квадрат
def loop():
    d = getlink("display1")
    if d == None:
        return
    draw_clear(0, 0, 40)
    draw_color(255, 200, 0, 255)
    p = int(tick) % 60
    draw_rect(p, 30, 20, 20)
    draw_color(0, 150, 255, 255)
    draw_circle(88, 88, 12)
    draw_line(0, 0, 175, 175)
    draw_flush(d)
"""},
        {"Счётчик с сохранением / Persistent counter", """
# state is saved with the map / state сохраняется вместе с картой
def setup():
    if "runs" not in state:
        state["runs"] = 0
    state["runs"] = state["runs"] + 1
    print("start number", state["runs"])

def loop():
    state["ticks"] = state.get("ticks", 0) + 1
    if state["ticks"] % 60 == 0:
        print("seconds:", state["ticks"] // 60)
"""},
        {"Датчик / Core items sensor", """
# Prints copper in a linked container / Выводит медь в контейнере
def loop():
    c = link(0)
    if c:
        print("copper:", sensor(c, Items.copper), "of", sensor(c, "itemCapacity"))
        print("power:", sensor(c, "power"))
        print_flush(getlink("message1"))
"""},
    };
}
