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
