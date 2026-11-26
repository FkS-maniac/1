# Blinks a lamp linked as lamp1 / Мигает лампой lamp1
def loop():
    lamp = getlink("lamp1")
    if lamp:
        on = int(time) % 2 == 0
        control(lamp, "enabled", 1 if on else 0)
