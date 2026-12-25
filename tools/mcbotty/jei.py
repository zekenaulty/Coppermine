"""Find JEI's own buttons on its recipe screen. Needs a bridge built with bridge/jei-controls.patch.

JEI draws its buttons itself and adds no widgets to the screen, so Session.widgets() never lists them. The patched bridge
reports them read-only, with the recipe each belongs to:

    jei.press(session, "craft", "transfer", recipe="minecraft:oak_stairs")            # JEI's + for that recipe
    jei.press(session, "craft many", "transfer", recipe="minecraft:oak_stairs", shift=True)
    jei.find(session, "transfer", recipe="minecraft:oak_stairs")["state"]             # enabled, disabled, absent, ambiguous

Roles: transfer, recipe_button (a recipe's other buttons), next_page, previous_page, next_category, previous_category.
press() moves the mouse onto the button and clicks it as a player would (Session.press). Nothing here transfers a recipe.
"""
import json


class NoControl(SystemExit):
    """The control a scenario asked for is disabled, absent or ambiguous."""


def report(session):
    """The bridge's report of JEI's recipe screen, or None when another screen is open."""
    screen = session.screen()
    if not (screen.get("class") or "").endswith(".RecipesGui"):
        return None
    if "jei" not in screen:
        raise SystemExit("this bridge doesn't report JEI's buttons; build it with bridge/jei-controls.patch")
    if screen["jei"].get("error"):
        raise SystemExit(f"JEI's buttons can't be read: {screen['jei']['error']}")
    return screen["jei"]


def categories(session):
    """The categories of the recipes on JEI's screen. Pages of notes have no buttons, so find() can't tell theirs."""
    shown = (report(session) or {"recipes": []}).get("recipes")
    if shown is None:
        raise SystemExit("this bridge doesn't list JEI's recipes; rebuild it with the current bridge/jei-controls.patch")
    return {recipe["category"] for recipe in shown}


def find(session, role, recipe=None, output=None, category=None):
    """Visible controls with this role and recipe context, as {"state", "matches"}. Hidden ones count as absent."""
    def fits(control):
        context = control.get("context", {})
        return (control["role"] == role and control["visible"] and recipe in (None, context.get("recipe"))
                and (output is None or output in context.get("outputs", [])) and category in (None, context.get("category")))

    matches = [control for control in (report(session) or {"controls": []})["controls"] if fits(control)]
    state = "absent" if not matches else "ambiguous" if len(matches) > 1 else "enabled" if matches[0]["active"] else "disabled"
    return {"state": state, "matches": matches}


def turn_to(session, step, role, **context):
    """Turn JEI's pages with its own arrow until a match shows, and return find()'s answer, or "absent" after the last.

    JEI sorts by what the player can craft now, so a recipe short of ingredients may not be on the first page.
    """
    while True:
        found = find(session, role, **context)
        if found["state"] != "absent" or find(session, "next_page")["state"] != "enabled":
            return found
        page = report(session)["page"]
        press(session, step, "next_page")
        session.act(step, "settle", 4)
        if report(session)["page"] <= page:  # the arrow wraps round from the last page to the first
            return find(session, role, **context)


def centre(control):
    return control["x"] + control["width"] / 2, control["y"] + control["height"] / 2


def press(session, step, role, shift=False, hover=None, **context):
    """Click the one enabled control that fits. Otherwise save STEP.png and STEP-controls.json and raise NoControl.

    hover names a frame to save with the mouse on the control, before the press. Returns the control as it was.
    """
    found = find(session, role, **context)
    if found["state"] != "enabled":
        name = step.replace(" ", "-")
        session.frame(name)
        (session.bridge.evidence / f"{name}-controls.json").write_text(
            json.dumps({"role": role, **context, **found}, indent=1) + "\n", encoding="utf-8")
        raise NoControl(f"{step}: {role} {context} is {found['state']}, see {name}.png")
    x, y = centre(found["matches"][0])
    if hover:
        session.act(step, "mouse", "move", "--x", x, "--y", y)
        session.act(step, "settle", 4)
        session.frame(hover)
    if shift:
        session.act(step, "raw-key", "key.keyboard.left.shift", "down")
    try:
        session.press(step, x, y)
    finally:
        if shift:
            session.act(step, "raw-key", "key.keyboard.left.shift", "up")
    return found["matches"][0]
