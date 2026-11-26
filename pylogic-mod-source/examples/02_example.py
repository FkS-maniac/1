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
