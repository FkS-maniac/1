package pylogic.ui;

import arc.Core;
import arc.input.KeyCode;
import arc.scene.event.InputEvent;
import arc.scene.event.InputListener;
import arc.scene.ui.*;
import arc.scene.ui.layout.Table;
import arc.util.Align;
import mindustry.gen.Icon;
import mindustry.ui.Styles;
import mindustry.ui.dialogs.BaseDialog;
import pylogic.PyConsoleBlock;
import pylogic.PyConsoleBlock.PyBuild;
import pylogic.py.PySecurity;

/** Диалог консоли: редактор, подсветка, автодополнение, лог, справка, примеры. */
public class PyConsoleDialog extends BaseDialog{
    private PyBuild build;
    private TextArea area;
    private Label preview;
    private Table suggestions;
    private Label logLabel;
    private Slider iptSlider, intervalSlider;
    private int seenLog = -1;
    private boolean ignoreChange;

    public PyConsoleDialog(){
        super("@pylogic.title");
        addCloseButton();
        shown(this::rebuild);
        onResize(this::rebuild);
    }

    public void show(PyBuild b){
        this.build = b;
        super.show();
    }

    private void rebuild(){
        if(build == null) return;
        cont.clear();
        buttons.clear();
        addCloseButton();

        area = new TextArea(build.code);
        area.setMaxLength(PySecurity.MAX_CODE);
        area.setPrefRows(16);
        area.changed(() -> { if(!ignoreChange) onChanged(); });
        // авто-отступ после Enter (также работает с экранной клавиатурой Android, т.к. символ '\n' приходит в keyTyped)
        area.addListener(new InputListener(){
            @Override public boolean keyTyped(InputEvent event, char c){
                if(c == '\n' || c == '\r') Core.app.post(PyConsoleDialog.this::autoIndent);
                return false;
            }
        });

        preview = new Label("");
        preview.setAlignment(Align.topLeft);
        preview.setWrap(false);

        suggestions = new Table();
        logLabel = new Label(() -> build.logText());
        logLabel.setWrap(true);

        boolean small = Core.graphics.getWidth() < 900;

        cont.table(t -> {
            t.add("@pylogic.editor").left().row();
            t.add(area).width(small ? Core.graphics.getWidth() * 0.9f : 460f).growY().padRight(6f);
            if(!small){
                t.pane(Styles.noBarPane, p -> p.add(preview).left().top()).width(340f).growY().get().setScrollingDisabled(false, false);
            }
            t.row();
            t.add(suggestions).colspan(2).left().minHeight(36f).row();
        }).grow().row();

        cont.table(t -> {
            t.add("@pylogic.ipt").padRight(6f);
            iptSlider = new Slider(PyConsoleBlock.IPT_MIN, PyConsoleBlock.IPT_MAX, 50f, false);
            iptSlider.setValue(build.ipt);
            Label il = new Label(() -> (int)iptSlider.getValue() + "");
            t.add(iptSlider).width(200f); t.add(il).width(60f).padRight(12f);
            t.add("@pylogic.interval").padRight(6f);
            intervalSlider = new Slider(1f, 60f, 1f, false);
            intervalSlider.setValue(build.interval);
            Label vl = new Label(() -> (int)intervalSlider.getValue() + "");
            t.add(intervalSlider).width(160f); t.add(vl).width(40f);
        }).left().row();

        cont.add("@pylogic.log").left().row();
        cont.pane(Styles.defaultPane, p -> p.add(logLabel).growX().left().top().pad(4f)).height(110f).growX().row();

        buttons.button("@pylogic.apply", Icon.ok, this::apply);
        buttons.button("@pylogic.stop", Icon.cancel, () -> {
            build.configure(build.pack(false));
            build.log("[stopped]");
        });
        buttons.button("@pylogic.clear", Icon.trash, () -> { area.setText(""); onChanged(); });
        buttons.button("@pylogic.examples", Icon.book, this::showExamples);
        buttons.button("@pylogic.help", Icon.info, this::showHelp);

        ignoreChange = true;
        area.setText(build.code);
        ignoreChange = false;
        onChanged();
    }

    private void apply(){
        String code = area.getText();
        build.ipt = (int)iptSlider.getValue();
        build.interval = (int)intervalSlider.getValue();
        build.code = code;
        build.configure(build.pack(true));
    }

    private void onChanged(){
        if(preview != null) preview.setText(PySyntax.highlight(area.getText()));
        updateSuggestions();
    }

    private void autoIndent(){
        String text = area.getText();
        int cur = area.getCursorPosition();
        if(cur <= 0 || cur > text.length()) return;
        int end = text.lastIndexOf('\n', cur - 1);
        if(end < 0) return;
        int start = text.lastIndexOf('\n', end - 1) + 1;
        String indent = PySyntax.indentFor(text.substring(start, end));
        if(indent.isEmpty()) return;
        ignoreChange = true;
        area.setText(text.substring(0, cur) + indent + text.substring(cur));
        area.setCursorPosition(cur + indent.length());
        ignoreChange = false;
        onChanged();
    }

    /** Подсказки по текущему слову под курсором. */
    private void updateSuggestions(){
        if(suggestions == null) return;
        suggestions.clear();
        String text = area.getText();
        int cur = Math.min(area.getCursorPosition(), text.length());
        int s = cur;
        while(s > 0 && (Character.isLetterOrDigit(text.charAt(s - 1)) || text.charAt(s - 1) == '_')) s--;
        String prefix = text.substring(s, cur);
        int shown = 0;
        for(String c : PyDocs.complete(prefix)){
            if(shown++ >= 8) break;
            suggestions.button(c, Styles.flatt, () -> {
                String t = area.getText();
                int cp = Math.min(area.getCursorPosition(), t.length());
                int st = cp;
                while(st > 0 && (Character.isLetterOrDigit(t.charAt(st - 1)) || t.charAt(st - 1) == '_')) st--;
                ignoreChange = true;
                area.setText(t.substring(0, st) + c + t.substring(cp));
                area.setCursorPosition(st + c.length());
                ignoreChange = false;
                onChanged();
            }).height(32f).pad(2f);
        }
    }

    private void showExamples(){
        BaseDialog d = new BaseDialog("@pylogic.examples");
        d.addCloseButton();
        for(String[] ex : PyExamples.ALL){
            d.cont.button(ex[0], Styles.flatt, () -> {
                ignoreChange = true; area.setText(ex[1]); ignoreChange = false;
                onChanged(); d.hide();
            }).growX().height(48f).row();
        }
        d.show();
    }

    private void showHelp(){
        BaseDialog d = new BaseDialog("@pylogic.help");
        d.addCloseButton();
        Label l = new Label(PyDocs.helpText());
        l.setWrap(true);
        d.cont.pane(p -> p.add(l).width(Math.min(700f, Core.graphics.getWidth() * 0.9f)).left().top()).grow();
        d.show();
    }
}
