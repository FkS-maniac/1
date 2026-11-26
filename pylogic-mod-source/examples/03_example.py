# Reads cell1[0], adds 1 and writes back / Читает cell1[0], увеличивает и пишет обратно
def loop():
    cell = getlink("cell1")
    if cell:
        v = read(cell, 0)
        write(cell, 0, v + 1)
        print("cell[0] =", v)
        print_flush(getlink("message1"))
