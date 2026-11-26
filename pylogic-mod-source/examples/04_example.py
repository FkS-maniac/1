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
