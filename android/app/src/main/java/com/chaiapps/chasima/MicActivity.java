package com.chaiapps.chasima;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;

/** 🎤 קופץ פעם אחת אחרי עדכון, רק אם המיקרופון עוד לא מאושר: כפתור אחד – ונפתח חלון האישור. */
public class MicActivity extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout l = Ui.screen(this);
        l.setGravity(Gravity.CENTER);
        boolean ask = "ask".equals(Perm.state(this, "mic"));
        Ui.text(this, l, "🎤", 80, Color.WHITE, false);
        Ui.text(this, l, "עוד צעד אחד", 30, Color.WHITE, true);
        Ui.text(this, l, ask ? "כדי שהפקודות הקוליות וההקלטות בצ'אט יעבדו – לוחצים \"אשר\", ובחלון שנפתח בוחרים \"בזמן השימוש באפליקציה\""
                : "המיקרופון חסום. מבקשים מאבא לאשר: חסימה חכמה ← קוד ← \"לאשר הרשאות\"", 19, 0xFFE2E8F0, false);
        if (ask) Ui.button(this, l, "✅ אשר", Ui.GREEN, v -> { if (!Perm.ask(this, "mic", 71)) finish(); });
        Ui.button(this, l, ask ? "אחר כך" : "בסדר", 0x33FFFFFF, v -> finish());
    }

    @Override
    public void onRequestPermissionsResult(int r, String[] p, int[] g) { super.onRequestPermissionsResult(r, p, g); finish(); }
}
