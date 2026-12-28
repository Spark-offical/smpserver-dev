package jp.kestrel;

import java.math.BigDecimal;
import java.math.MathContext;

/** Keys in row order. The wide zero occupies one logical key. */
final class PhoneCalculator {
    private static final String KEYS="C±%÷789×456−123+0.=";
    private static final MathContext MC=new MathContext(9);
    private String display="0";
    private BigDecimal left;
    private char operation;
    private boolean fresh;

    String display() { return display; }

    void press(int index) {
        char key=KEYS.charAt(index);
        if (key=='C' || display.equals("エラー")) {
            display="0";
            left=null;
            fresh=false;
            if (key=='C') return;
        }
        if (Character.isDigit(key) || key=='.') {
            if (fresh) display="0";
            fresh=false;
            if (key=='.') {
                if (!display.contains(".")) display+=".";
            } else if (display.equals("0")) display=String.valueOf(key);
            else if (display.replace("-","").replace(".","").length()<9) display+=key;
            return;
        }
        BigDecimal b=new BigDecimal(display);
        if (key=='±') { show(b.negate()); return; }
        if (key=='%') {
            if (left!=null && (operation=='+' || operation=='−')) b=b.multiply(left,MC);
            show(b.movePointLeft(2));
            fresh=false;
            return;
        }
        try {
            if (left!=null && !fresh) {
                b=switch (operation) {
                    case '+' -> left.add(b,MC);
                    case '−' -> left.subtract(b,MC);
                    case '×' -> left.multiply(b,MC);
                    case '÷' -> left.divide(b,MC);
                    default -> b;
                };
            } else if (left!=null) b=left;
            show(b);
            operation=key;
            left=key=='='?null:b;
            fresh=true;
        } catch (ArithmeticException e) {
            display="エラー";
            left=null;
        }
    }

    private void show(BigDecimal value) {
        String s=value.stripTrailingZeros().toPlainString();
        display=s.length()>12?"エラー":s;
    }
}
