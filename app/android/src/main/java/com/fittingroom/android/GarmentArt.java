package com.fittingroom.android;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;

import java.util.Locale;

final class GarmentArt {
    private final Canvas canvas;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int fabric, seam, outline, light;
    private final String name;

    static Bitmap render(Garments.Type type, String hex) {
        Bitmap image = Bitmap.createBitmap(216, 216, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(image);
        canvas.scale(1.8f, 1.8f);
        new GarmentArt(canvas, type, hex).draw(type.shape);
        return image;
    }

    private GarmentArt(Canvas canvas, Garments.Type type, String hex) {
        this.canvas = canvas;
        this.name = type.name.toLowerCase(Locale.ROOT);
        fabric = hex.matches("#[a-fA-F0-9]{6}") ? Color.parseColor(hex) : Color.WHITE;
        boolean dark = (Color.red(fabric) * 3 + Color.green(fabric) * 6 + Color.blue(fabric)) < 1100;
        seam = mix(fabric, dark ? Color.WHITE : 0xff43474a, .35f);
        outline = mix(fabric, dark ? Color.WHITE : 0xff343942, dark ? .27f : .53f);
        light = mix(fabric, Color.WHITE, .20f);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeCap(Paint.Cap.ROUND);
    }

    private void draw(String shape) {
        switch (shape) {
            case "pants": case "shorts": case "brief": legs(shape); break;
            case "skirt": case "dress": skirt(shape.equals("dress")); break;
            case "suit": legs("suit"); torso("tank", 58); break;
            case "trainer": case "flat": case "boot": case "sandal": case "heel": shoe(shape); break;
            case "hat": case "knitcap": case "cap": hat(shape); break;
            case "bag": bag(); break;
            case "wrap": wrap(); break;
            case "glasses":
                polygon(fabric, 17,48, 51,48, 54,58, 50,69, 24,71, 17,64);
                polygon(fabric, 66,58, 69,48, 103,48, 103,64, 96,71, 70,69);
                line(8,48, 17,52); line(103,52, 112,48); line(54,56, 66,56);
                break;
            case "small": small(); break;
            case "hand": hand(); break;
            case "bra":
                polygon(fabric, 21,63, 28,50, 44,51, 60,65, 76,51, 92,50, 99,63, 96,80, 24,80);
                line(27,56, 28,39, 37,39, 44,51); line(93,56, 92,39, 83,39, 76,51); line(24,74, 96,74);
                break;
            default: torso(shape, shape.equals("coat") ? 107 : 92);
        }
    }

    private void torso(String shape, int hem) {
        boolean sleeveless = shape.equals("vest") || shape.equals("tank") || has("vest", "basketball");
        boolean shortSleeve = shape.equals("tee") || has("polo", "short-sleeve", "cap-sleeve");
        boolean open = has("cardigan", "zip", "biker", "coat", "trench", "jacket", "blazer")
            || shape.equals("shirt") || shape.equals("blouse") || shape.equals("vest");
        boolean asymmetric = has("one-shoulder", "biker", "double-rider", "wrap", "surplice");
        boolean lapel = shape.equals("blazer") || shape.equals("coat") || has("biker", "trucker", "denim", "collar", "polo");
        if (shape.equals("hood")) {
            Path hood = new Path();
            hood.moveTo(44,34); hood.cubicTo(32,6, 87,4, 76,34);
            hood.lineTo(61,42); hood.close();
            fill(hood, light);
            line(49,29, 60,37, 71,29);
        }
        if (hem == 92 && has("crop", "shrug", "bolero")) hem = 72;
        if (hem == 92 && has("longline", "tunic", "parka")) hem = 101;
        if (has("bandeau", "tube", "corset", "bustier")) {
            polygon(fabric, 35,44, 48,40, 60,46, 72,40, 85,44, 79,78, 41,78);
            line(49,47, 51,76); line(71,47, 69,76);
            return;
        }
        int neck = has("v-neck", "wrap", "halter") ? 43 : has("turtleneck", "mock-neck", "roll-neck") ? 24 : 32;
        int waist = has("oversized", "boxy") ? 29 : has("fitted", "corset") ? 43 : 35;
        int edge = has("peplum", "boxy", "wide", "cape") ? 26 : waist;
        if (hem == 58) edge = 39;
        Path body = new Path();
        body.moveTo(47,24);
        if (neck == 32) body.quadTo(60,40, 73,24);
        else { body.lineTo(asymmetric ? 65 : 60,neck); body.lineTo(73,24); }
        body.lineTo(85,28);
        if (sleeveless) {
            body.quadTo(78,46, 86,53); body.lineTo(120-edge,hem);
            body.lineTo(edge,hem); body.lineTo(34,53); body.quadTo(42,46,35,28);
        } else {
            int wrist = shortSleeve ? 59 : Math.min(hem - 4, 89);
            int sleeve = has("puff", "bishop") ? 112 : 106;
            body.lineTo(sleeve,wrist - 3); body.lineTo(92,wrist);
            body.lineTo(84,55); body.lineTo(120-edge,hem); body.lineTo(edge,hem);
            body.lineTo(36,55); body.lineTo(28,wrist); body.lineTo(120-sleeve,wrist-3); body.lineTo(35,28);
        }
        body.close();
        fill(body, fabric);
        if (lapel) {
            line(47,24, 42,39, 50,40, 47,46, 60,58, 73,47, 70,40, 78,39, 74,25);
        } else if (shape.equals("shirt") || shape.equals("blouse")) {
            line(47,25, 48,39, 59,33, 72,39, 73,25);
        } else if (!shape.equals("hood")) line(47,29, 53,35, 60,37, 67,35, 73,29);
        if (open) {
            int base = asymmetric ? 46 : 60;
            line(60,lapel ? 57 : 35, base,hem-2);
            for (int y = lapel ? 63 : 44; y < hem - 5; y += 9) dot(base + 3,y,1);
            if (has("double-breasted", "peacoat")) for (int y = 64; y < hem - 6; y += 9) dot(73,y,1);
        }
        if (shape.equals("hood")) {
            line(54,34, 53,53); line(66,34, 67,50);
            if (hem > 76 && !open) polygon(light, 49,70, 71,70, 77,82, 43,82);
        }
        if (has("denim", "chore", "field", "cargo", "western", "utility", "pocket")) {
            line(44,46, 54,46, 54,54, 49,57, 44,54, 44,46);
            if (!has("pocket t-shirt")) line(66,46, 76,46, 76,54, 71,57, 66,54, 66,46);
        }
        if (has("puffer", "quilt", "striped", "fair isle")) {
            for (int y = 51; y < hem-4; y += 9) line(39,y, 81,y);
        }
        if (has("ribbed", "cable", "waffle", "corduroy")) {
            for (int x = 43; x < 81; x += 7) line(x,43, x,hem - 6);
        }
        if (has("leather jacket", "biker", "double-rider")) {
            line(37,33, 22,71); line(82,34, 96,69);
            line(48,65, 40,78); line(72,65, 80,78);
        }
        if (has("denim jacket", "trucker")) {
            line(37,38, 49,43, 60,40, 71,43, 83,38);
            line(48,58, 45,86); line(72,58, 75,86);
        }
        if (has("trench", "belted", "wrap coat")) polygon(light, 35,66, 85,66, 85,71, 35,71);
        if (hem > 63) line(edge + 2,hem-5, 118-edge,hem-5);
    }

    private void legs(String shape) {
        int high = shape.equals("suit") ? 53 : shape.equals("brief") ? 45 : has("high-rise", "paperbag") ? 15 : 24;
        int hem = shape.equals("brief") ? 74 : shape.equals("shorts") || has("shortall", "romper", "playsuit")
            ? (has("bermuda","board shorts","cycling") ? 77 : 66) : has("cropped","capri") ? 87 : 106;
        int spread = has("flare", "bootcut", "wide", "palazzo", "culotte", "baggy") ? 17 :
            has("skinny", "legging", "tapered", "jogger", "brief", "thong") ? 41 : 28;
        int crotch = high + (shape.equals("brief") ? 25 : 30);
        polygon(fabric, 35,high, 85,high, 91,high+21, 120-spread,hem, 65,hem, 60,crotch, 55,hem, spread,hem, 29,high+21);
        line(35,high+6, 85,high+6); line(60,high+7, 60,high+20); dot(60,high+3,1);
        if (!shape.equals("brief")) {
            line(34,high+15, 45,high+13, 48,high+7); line(86,high+15, 75,high+13, 72,high+7);
            if (has("cargo", "carpenter")) {
                polygon(light, 31,crotch-3, 46,crotch-3, 46,crotch+9, 32,crotch+9);
                polygon(light, 74,crotch-3, 89,crotch-3, 88,crotch+9, 74,crotch+9);
            }
            if (has("pleated")) { line(49,high+8, 46,high+23); line(71,high+8, 74,high+23); }
        }
    }

    private void skirt(boolean dress) {
        int waist = dress ? 56 : 30;
        int hem = has("mini", "tennis", "baby-doll") ? 78 : has("midi", "tea dress") ? 94 : 107;
        int edge = has("pencil", "straight", "sheath", "bodycon", "column") ? 36 :
            has("gown", "flare", "circle", "tiered", "tulle") ? 15 : 25;
        polygon(fabric, 42,waist, 78,waist, 120-edge,hem, edge,has("asymmetric") ? hem-15 : hem);
        if (dress) torso(has("strapless", "slip", "sundress", "tank", "halter", "pinafore") ? "tank" :
            has("shirt") ? "shirt" : has("sweater", "wrap") ? "long" : "tee", 58);
        line(41,waist+5, 79,waist+5);
        if (has("pleat", "tiered", "prairie", "tulle", "gown")) {
            for (int x = 45; x <= 75; x += 6) line(x,waist+7, 60+(x-60)*2,hem-4);
        }
        if (has("wrap", "bias", "slit", "sarong")) line(74,waist+6, 50,hem);
    }

    private void shoe(String shape) {
        canvas.translate(0, 12);
        int upper = shape.equals("boot") ? (has("knee", "riding", "wellington") ? 9 : 25) :
            has("high-top", "basketball") ? 39 : shape.equals("trainer") ? 50 : 61;
        if (shape.equals("heel")) {
            polygon(fabric, 18,48, 37,58, 55,72, 87,74, 104,82, 101,89, 70,90, 53,82, 33,63, 30,92, 24,92, 22,64);
            line(36,66, 58,83, 88,86, 101,86);
            return;
        }
        Path body = new Path();
        body.moveTo(18,80); body.quadTo(12,72,19,upper+4); body.lineTo(43,upper);
        body.quadTo(49,57, 66,64); body.lineTo(93,70);
        body.quadTo(110,72,107,83); body.quadTo(93,92,18,85); body.close();
        fill(body, fabric);
        int sole = has("platform", "chunky") ? 12 : 6;
        polygon(light, 17,80, 59,82, 106,79, 107,79+sole, 81,83+sole, 20,83+sole);
        if (shape.equals("sandal")) {
            polygon(light, 23,67, 36,64, 41,80, 27,80);
            polygon(light, 52,66, 64,67, 68,81, 55,81);
            line(70,70, 80,79);
        } else if (shape.equals("flat")) {
            line(20,upper+5, 44,upper+4, 59,69, 43,73, 23,70);
            if (has("mary jane", "monk", "loafer")) polygon(light, 48,65, 58,68, 52,75, 41,74);
        } else {
            line(20,upper+10, 31,upper+8, 40,75, 30,80);
            line(77,68, 72,75, 98,76);
            if (has("chelsea", "sock")) polygon(light, 23,upper+9, 38,upper+7, 41,upper+32, 24,upper+34);
            else for (int i = 0; i < 4; i++) line(43+i*5,58+i*3, 50+i*5,54+i*3);
            if (has("suede", "canvas", "mesh")) {
                for (int x = 78; x < 97; x += 4) dot(x,73+(x%3),1);
            }
            if (has("leather trainers")) line(46,76, 57,73, 71,73);
        }
    }

    private void hat(String shape) {
        int top = has("slouch", "fedora", "panama", "trapper") ? 33 : 43;
        Path crown = new Path();
        crown.moveTo(24,69); crown.cubicTo(22,top, 43,top-13, 60,top-13);
        crown.cubicTo(78,top-13, 97,top,96,69); crown.close();
        fill(crown, fabric);
        if (shape.equals("cap")) {
            polygon(light, 40,69, 92,67, 112,78, 95,84, 65,81);
            line(60,top-10, 74,46, 78,67);
        } else if (shape.equals("hat")) {
            int brim = has("wide", "sun", "cowboy") ? 5 : 12;
            polygon(light, 24,62, 96,62, 120-brim,78, 94,87, 28,87, brim,78);
            line(25,62, 95,62);
        } else {
            if (has("pom-pom")) ellipse(52,15,68,31,light);
            polygon(light, 23,63, 97,63, 97,78, 23,78);
            if (has("ribbed", "beanie")) for (int x = 30; x < 94; x += 7) line(x,65, x,76);
            if (has("balaclava")) ellipse(41,43,79,61, outline);
        }
    }

    private void bag() {
        int top = has("clutch", "wristlet", "belt bag") ? 54 : 45;
        int bottom = has("clutch", "belt bag", "baguette") ? 84 : 100;
        int edge = has("backpack", "bucket") ? 31 : has("duffel", "weekender") ? 12 : 21;
        if (top == 45) {
            Path strap = new Path();
            strap.moveTo(edge+8,top+3); strap.cubicTo(edge+7,6, 113-edge,6, 112-edge,top+3);
            stroke(strap, outline, 6); stroke(strap, light, 3.7f);
        }
        polygon(fabric, edge+3,top, 117-edge,top, 120-edge,bottom-7, 112-edge,bottom, edge+8,bottom, edge,bottom-7);
        if (has("clutch", "satchel", "messenger", "saddle")) polygon(light, edge+3,top, 117-edge,top, 114-edge,top+13, 60,top+21, edge+7,top+13);
        else line(edge+5,top+7, 115-edge,top+7);
        if (has("backpack", "tote")) polygon(light, 46,top+20, 74,top+20, 74,bottom-8, 46,bottom-8);
        if (has("straw", "basket")) for (int y = top+11; y < bottom-3; y += 5) line(edge+8,y, 112-edge,y);
    }

    private void wrap() {
        if (has("belt", "cummerbund")) {
            polygon(fabric, 16,51, 104,51, 104,69, 16,69);
            polygon(light, 24,47, 43,47, 43,73, 24,73);
            for (int x = 68; x < 100; x += 7) dot(x,60,1);
        } else if (has("bow tie")) polygon(fabric, 17,43, 60,54, 103,43, 103,77, 60,66, 17,77);
        else if (has("tie", "ascot")) polygon(fabric, 54,21, 66,21, 69,34, 63,40, 72,88, 60,103, 48,88, 57,40, 51,34);
        else {
            ellipse(26,21,94,63,light);
            polygon(fabric, 30,42, 48,48, 47,99, 25,103);
            polygon(fabric, 71,47, 89,41, 94,96, 72,91);
            for (int x = 28; x < 47; x += 4) line(x,96,x,103);
        }
    }

    private void small() {
        if (has("watch")) {
            polygon(light, 49,16, 71,16, 73,104, 47,104);
            ellipse(41,41,79,79,fabric);
            line(60,49,60,60,68,62);
        } else if (has("ring", "bangle", "bracelet")) {
            ellipse(32,39,88,83,fabric); ellipse(41,48,79,74,light);
            if (has("signet", "stud")) ellipse(52,35,68,48,light);
        } else if (has("necklace", "choker")) {
            Path chain = new Path();
            chain.moveTo(32,31); chain.cubicTo(27,82,93,82,88,31);
            stroke(chain,outline,2.3f); ellipse(56,69,64,80,fabric);
        } else {
            ellipse(36,46,52,73,fabric); ellipse(68,46,84,73,fabric);
            if (has("drop", "hoop")) { ellipse(39,58,49,78,light); ellipse(71,58,81,78,light); }
        }
    }

    private void hand() {
        canvas.scale(.73f,.73f,60,60);
        if (has("sock", "tight", "leg warmer")) {
            int cuff = has("ankle", "no-show") ? 51 : 20;
            polygon(fabric, 42,cuff, 70,cuff, 71,68, 92,76, 100,84, 94,97, 73,95, 42,83);
            line(44,cuff+8, 68,cuff+8);
        } else {
            polygon(fabric, 40,96, 40,77, 26,61, 29,53, 40,59, 43,29, 51,26, 57,42, 60,22, 68,22, 73,42,
                77,28, 84,30, 84,57, 89,47, 95,51, 89,72, 78,86, 78,96);
            line(41,87, 78,87);
        }
    }

    private boolean has(String... words) {
        for (String word : words) if (name.contains(word)) return true;
        return false;
    }

    private void polygon(int fill, int... xy) {
        Path path = path(xy);
        path.close();
        fill(path, fill);
    }

    private void line(int... xy) { stroke(path(xy), seam, 1.15f); }

    private Path path(int... xy) {
        Path path = new Path();
        path.moveTo(xy[0],xy[1]);
        for (int i = 2; i < xy.length; i += 2) path.lineTo(xy[i],xy[i+1]);
        return path;
    }

    private void fill(Path path, int color) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        canvas.drawPath(path,paint);
        stroke(path,outline,1.15f);
    }

    private void stroke(Path path, int color, float width) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(width);
        paint.setColor(color);
        canvas.drawPath(path,paint);
    }

    private void ellipse(int x, int y, int r, int b, int color) {
        Path path = new Path();
        path.addOval(x,y,r,b,Path.Direction.CW);
        fill(path,color);
    }

    private void dot(int x, int y, int radius) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(seam);
        canvas.drawCircle(x,y,radius,paint);
    }

    private static int mix(int from, int to, float fraction) {
        return Color.rgb(Math.round(Color.red(from)*(1-fraction)+Color.red(to)*fraction),
            Math.round(Color.green(from)*(1-fraction)+Color.green(to)*fraction),
            Math.round(Color.blue(from)*(1-fraction)+Color.blue(to)*fraction));
    }
}
