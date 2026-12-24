package mo.shunlu;

final class Palette {
    static final String[] NAMES={"藤紫","青瓷","暖米","雾灰"};
    static final int[] SWATCHES={0xff6b53a8,0xff2e7d6f,0xff9c6644,0xff444d5c};

    final int bg,panel,surfaceAlt,border,line,ink,sub,muted;
    final int accent,accentTop,accentBottom,accentStroke,wash,reverse,shadow;
    final int red,redWash,deliverInk,deliverWash,waitInk,waitWash;

    private Palette(int bg,int panel,int surfaceAlt,int border,int line,int ink,int sub,int muted,
                    int accent,int accentTop,int accentBottom,int accentStroke,int wash,int reverse,int shadow,
                    int red,int redWash,int deliverInk,int deliverWash,int waitInk,int waitWash){
        this.bg=bg;this.panel=panel;this.surfaceAlt=surfaceAlt;this.border=border;this.line=line;
        this.ink=ink;this.sub=sub;this.muted=muted;
        this.accent=accent;this.accentTop=accentTop;this.accentBottom=accentBottom;
        this.accentStroke=accentStroke;this.wash=wash;this.reverse=reverse;this.shadow=shadow;
        this.red=red;this.redWash=redWash;
        this.deliverInk=deliverInk;this.deliverWash=deliverWash;
        this.waitInk=waitInk;this.waitWash=waitWash;
    }

    static int clamp(int index){
        return index>=0&&index<NAMES.length?index:0;
    }

    static Palette of(int themeIndex,boolean night){
        int idx=clamp(themeIndex);
        int red=night?0xfff09999:0xffbf474d;
        int redWash=night?0xff3c262a:0xfffbecee;
        int deliverInk=night?0xff8cd5c3:(idx==1?0xff236b5e:0xff2b7a69);
        int deliverWash=night?0xff223834:0xffe9f5f1;
        int waitInk=night?0xffd9be99:0xff8c6b43;
        int waitWash=night?0xff383129:0xfff6f0e6;
        switch(idx){
            case 1:
                if(night)return new Palette(
                    0xff151c1b,0xff1e2726,0xff192220,0xff2e3b39,0xff283432,0xffecf5f3,0xff9eb2ae,0xff6e827e,
                    0xff8cd5c3,0xff294a44,0xff203c37,0xff3a645c,0xff223834,0xff102420,0,
                    red,redWash,deliverInk,deliverWash,waitInk,waitWash);
                return new Palette(
                    0xfff4f8f7,0xffffffff,0xffebf2f0,0xffdee8e5,0xffe6efec,0xff1c2927,0xff5d706c,0xff8a9d99,
                    0xff2e7d6f,0xff3a8d7e,0xff276e61,0,0xffe6f4f0,0xffffffff,0x44276e61,
                    red,redWash,deliverInk,deliverWash,waitInk,waitWash);
            case 2:
                if(night)return new Palette(
                    0xff1c1815,0xff27221e,0xff211d19,0xff39322c,0xff322c26,0xfff7f1ea,0xffb7aaa0,0xff84786e,
                    0xffe2b492,0xff563f30,0xff453124,0xff6e5341,0xff382c24,0xff26170d,0,
                    red,redWash,deliverInk,deliverWash,waitInk,waitWash);
                return new Palette(
                    0xfff9f6f1,0xfffffdf9,0xfff2ece3,0xffe9e0d4,0xfff0e8dd,0xff2c241d,0xff75685b,0xffa09284,
                    0xff9c6644,0xffae7653,0xff8b5838,0,0xfff6ece2,0xffffffff,0x448b5838,
                    red,redWash,deliverInk,deliverWash,waitInk,waitWash);
            case 3:
                if(night)return new Palette(
                    0xff17181b,0xff212328,0xff1c1e22,0xff31343c,0xff2b2e35,0xfff1f3f6,0xffa2a8b3,0xff737985,
                    0xffc8d0dc,0xff3d434f,0xff303540,0xff515866,0xff2c3039,0xff15181e,0,
                    red,redWash,deliverInk,deliverWash,waitInk,waitWash);
                return new Palette(
                    0xfff5f6f8,0xffffffff,0xffeceef2,0xffe1e4ea,0xffeaecef,0xff1f2329,0xff646b76,0xff9198a4,
                    0xff444d5c,0xff525c6d,0xff39414e,0,0xffeceff4,0xffffffff,0x3d39414e,
                    red,redWash,deliverInk,deliverWash,waitInk,waitWash);
            default:
                if(night)return new Palette(
                    0xff191820,0xff24222d,0xff1f1d27,0xff353242,0xff302d3b,0xfff3effb,0xffaba3bc,0xff7b748c,
                    0xffc8b8f2,0xff4f4275,0xff3e335e,0xff61538b,0xff352f47,0xff1f1633,0,
                    red,redWash,deliverInk,deliverWash,waitInk,waitWash);
                return new Palette(
                    0xfff7f6fa,0xffffffff,0xfff0eef6,0xffe7e3f0,0xffedeaf4,0xff231f2e,0xff6f6880,0xff9891a8,
                    0xff6b53a8,0xff7963b5,0xff5f4999,0,0xffefebf9,0xffffffff,0x445f4999,
                    red,redWash,deliverInk,deliverWash,waitInk,waitWash);
        }
    }
}
