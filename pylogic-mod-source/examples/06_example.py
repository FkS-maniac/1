# Prints copper in a linked container / Выводит медь в контейнере
def loop():
    c = link(0)
    if c:
        print("copper:", sensor(c, Items.copper), "of", sensor(c, "itemCapacity"))
        print("power:", sensor(c, "power"))
        print_flush(getlink("message1"))
