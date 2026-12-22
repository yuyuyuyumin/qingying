package dev.yingji.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** 「捐赠开发者」页：真诚的说明、金额选择、相册收款码入口与感谢反馈。 */
public class DonateActivity extends Activity {
    private static final int[] PRESETS = {5, 10, 20, 50};

    private final TextView[] presetChips = new TextView[4];
    private TextView customChip;
    private TextView amountHintTv, payNoteTv, payBtn, thankBodyTv, heroTitle;
    private LinearLayout thankCard;

    private int amount = 10;
    private boolean custom = false;
    private String customLabel = "¥10";
    /** 是否内置了收款码资源（公开源码默认不含，避免泄露个人收款码）。 */
    private boolean hasQr = true;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Ui.BG);
        scroll.setFillViewport(true);
        LinearLayout root = Ui.col(this);
        root.setPadding(Ui.dp(this, 20), Ui.dp(this, 8), Ui.dp(this, 20), Ui.dp(this, 36));
        scroll.addView(root, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);

        buildTopBar(root);
        buildHero(root);
        buildStory(root);
        buildAmountCard(root);
        buildPayCard(root);
        buildThankCard(root);
        buildNotes(root);
        refreshAmount();
        if (Prefs.donateTime(this) > 0) {
            showThankCard(Prefs.donateAmount(this), Prefs.donateTime(this));
        }
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }

    // ---------------- 顶部 ----------------

    private void buildTopBar(LinearLayout root) {
        LinearLayout bar = Ui.row(this);
        ImageView back = Ui.iconButton(this, R.drawable.ic_arrow_back, Ui.WHITE, 22, 0);
        back.setContentDescription("返回");
        back.setOnClickListener(v -> finish());
        bar.addView(back);
        TextView title = Ui.tv(this, "捐赠开发者", 20, Ui.WHITE, true);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.leftMargin = dp(4);
        bar.addView(title, tlp);
        root.addView(bar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
    }

    // ---------------- 顶部心意卡 ----------------

    private void buildHero(LinearLayout root) {
        LinearLayout card = Ui.col(this);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setBackground(Ui.roundStroke(Ui.SURFACE, Ui.STROKE, 1, 24, this));
        card.setPadding(dp(20), dp(24), dp(20), dp(22));

        FrameLayout heartWrap = new FrameLayout(this);
        heartWrap.setBackground(Ui.round(0xFF432B29, 34, this));
        ImageView heart = Ui.icon(this, R.drawable.ic_favorite, Ui.RED, 32);
        FrameLayout.LayoutParams hlp = new FrameLayout.LayoutParams(dp(32), dp(32));
        hlp.gravity = Gravity.CENTER;
        heartWrap.addView(heart, hlp);
        card.addView(heartWrap, new LinearLayout.LayoutParams(dp(68), dp(68)));

        heroTitle = Ui.tv(this, "谢谢你愿意看到这里", 19, Ui.WHITE, true);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp(14);
        card.addView(heroTitle, tlp);

        TextView sub = Ui.tv(this, "轻盈 · 一名学生开发者的闲暇之作", 12, Ui.WHITE, false);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(6);
        card.addView(sub, slp);

        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(12);
        root.addView(card, clp);
    }

    // ---------------- 正文 ----------------

    private void buildStory(LinearLayout root) {
        LinearLayout card = Ui.col(this);
        card.setBackground(Ui.roundStroke(Ui.SURFACE, Ui.STROKE, 1, 20, this));
        card.setPadding(dp(18), dp(18), dp(18), dp(18));

        TextView lead = Ui.tv(this, "你好，我是「轻盈」的开发者，也是一名在校学生。", 15, Ui.WHITE, true);
        lead.setLineSpacing(dp(4), 1f);
        card.addView(lead);

        String[] paras = {
                "这个程序是我在课余时间一点点做出来的：白天上课，晚上和周末写代码、调定位、改界面，遇到不同品牌的手机，常常要反复折腾到很晚。它没有广告，也不收费；后续的系统适配和维护，我还会继续做下去。辛苦是真的，但把它做得更轻、更好用，也是我真心想做的事。",
                "如果它刚好帮到了你，愿意请我喝杯奶茶、吃顿饭，我会很感激。捐赠完全自愿，金额随意，不会解锁或限制任何功能。"
        };
        for (String p : paras) {
            TextView t = Ui.tv(this, p, 14, Ui.WHITE, false);
            t.setLineSpacing(dp(4), 1f);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(12);
            card.addView(t, lp);
        }

        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(12);
        root.addView(card, clp);
    }

    // ---------------- 金额选择 ----------------

    private void buildAmountCard(LinearLayout root) {
        LinearLayout card = Ui.col(this);
        card.setBackground(Ui.roundStroke(Ui.SURFACE, Ui.STROKE, 1, 20, this));
        card.setPadding(dp(16), dp(16), dp(16), dp(16));

        card.addView(Ui.tv(this, "选择金额", 13, Ui.WHITE, true));
        TextView sub = Ui.tv(this, "只是心意的参考，扫码时按所选金额支付即可", 12, Ui.WHITE, false);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(3);
        card.addView(sub, slp);

        LinearLayout chips = Ui.row(this);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(12);
        card.addView(chips, rlp);
        for (int i = 0; i < PRESETS.length; i++) {
            final int value = PRESETS[i];
            TextView chip = Ui.chip(this, "¥" + value);
            chip.setGravity(Gravity.CENTER);
            chip.setTextSize(13);
            chip.setPadding(dp(4), dp(7), dp(4), dp(7));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            if (i > 0) lp.leftMargin = dp(6);
            chips.addView(chip, lp);
            chip.setOnClickListener(v -> {
                custom = false;
                amount = value;
                refreshAmount();
            });
            presetChips[i] = chip;
        }
        customChip = Ui.chip(this, "自定义");
        customChip.setGravity(Gravity.CENTER);
        customChip.setTextSize(13);
        customChip.setPadding(dp(4), dp(7), dp(4), dp(7));
        LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        olp.leftMargin = dp(6);
        chips.addView(customChip, olp);
        customChip.setOnClickListener(v -> askCustomAmount());

        amountHintTv = Ui.tv(this, "", 12, Ui.WHITE, false);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = dp(10);
        card.addView(amountHintTv, hlp);

        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(12);
        root.addView(card, clp);
    }

    private void askCustomAmount() {
        EditText et = new EditText(this);
        et.setInputType(InputType.TYPE_CLASS_NUMBER);
        et.setSingleLine(true);
        et.setTextColor(Ui.WHITE);
        et.setHintTextColor(Ui.HINT);
        et.setHint("请输入 1 ~ 2000 的整数");
        FrameLayout wrap = new FrameLayout(this);
        wrap.setPadding(dp(20), dp(4), dp(20), 0);
        wrap.addView(et, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        new AlertDialog.Builder(this)
                .setTitle("自定义金额（元）")
                .setView(wrap)
                .setPositiveButton("确定", (d, w) -> {
                    try {
                        int v = Integer.parseInt(et.getText().toString().trim());
                        if (v < 1 || v > 2000) {
                            Ui.snackbar(this, "请输入 1 ~ 2000 之间的整数");
                            return;
                        }
                        custom = true;
                        amount = v;
                        customLabel = "¥" + v;
                        refreshAmount();
                    } catch (Exception e) {
                        Ui.snackbar(this, "请输入有效的整数金额");
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private String amountText() {
        return custom ? customLabel : ("¥" + amount);
    }

    private void refreshAmount() {
        for (int i = 0; i < PRESETS.length; i++) {
            Ui.styleChip(presetChips[i], !custom && PRESETS[i] == amount, this);
        }
        Ui.styleChip(customChip, custom, this);
        if (custom) customChip.setText(customLabel);
        else customChip.setText("自定义");
        amountHintTv.setText("已选择 " + amountText() + " · 量力而行，心意最重要");
        if (hasQr) {
            payBtn.setText("打开相册查看赞赏码（" + amountText() + "）");
            payNoteTv.setText("赞赏码也保存在手机相册里，方便随时取用。"
                    + "\n用微信扫一扫，按所选的 " + amountText() + " 赞赏即可；金额只是参考，量力而行。");
        } else {
            payNoteTv.setText("当前构建未内置赞赏码，捐赠入口不可用；如需支持开发者，请通过项目主页了解。");
        }
    }

    // ---------------- 收款码入口 ----------------

    private void buildPayCard(LinearLayout root) {
        LinearLayout card = Ui.col(this);
        card.setBackground(Ui.roundStroke(Ui.SURFACE, Ui.STROKE, 1, 20, this));
        card.setPadding(dp(16), dp(16), dp(16), dp(16));

        LinearLayout headRow = Ui.row(this);
        headRow.addView(Ui.tv(this, "扫码赞赏", 15, Ui.WHITE, true));
        View spacer = new View(this);
        headRow.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1));
        headRow.addView(Ui.badge(this, "微信赞赏码", Ui.SURFACE_2, Ui.WHITE));
        card.addView(headRow);

        TextView sub = Ui.tv(this, "打开微信扫一扫，或长按识别下面的赞赏码", 12, Ui.WHITE, false);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(3);
        card.addView(sub, slp);

        // 二维码卡片：仅当 res 内置了 donate_qr 图片时显示（公开源码默认不含，避免泄露个人收款码）
        int qrRes = getResources().getIdentifier("donate_qr", "drawable", getPackageName());
        hasQr = qrRes != 0;
        FrameLayout qrWrap = new FrameLayout(this);
        if (hasQr) {
            qrWrap.setBackground(Ui.round(Ui.WHITE, 18, this));
            qrWrap.setPadding(dp(10), dp(10), dp(10), dp(10));
            ImageView qr = new ImageView(this);
            qr.setImageResource(qrRes);
            qr.setAdjustViewBounds(true);
            qr.setScaleType(ImageView.ScaleType.FIT_CENTER);
            qr.setContentDescription("微信赞赏码");
            FrameLayout.LayoutParams qlp = new FrameLayout.LayoutParams(
                    dp(230), ViewGroup.LayoutParams.WRAP_CONTENT);
            qlp.gravity = Gravity.CENTER;
            qrWrap.addView(qr, qlp);
        } else {
            qrWrap.setBackground(Ui.round(Ui.SURFACE_2, 18, this));
            qrWrap.setPadding(dp(18), dp(20), dp(18), dp(20));
            TextView ph = Ui.tv(this,
                    "此构建未内置赞赏码\n\n将你的赞赏码保存为\nres/drawable-nodpi/donate_qr.png 后重新构建即可显示",
                    12, Ui.WHITE, false);
            ph.setGravity(Gravity.CENTER);
            ph.setLineSpacing(dp(3), 1f);
            qrWrap.addView(ph, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        LinearLayout.LayoutParams wrapLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wrapLp.topMargin = dp(14);
        wrapLp.gravity = Gravity.CENTER_HORIZONTAL;
        card.addView(qrWrap, wrapLp);

        payNoteTv = Ui.tv(this, "", 12, Ui.WHITE, false);
        payNoteTv.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = dp(12);
        card.addView(payNoteTv, nlp);

        payBtn = Ui.btn(this, "打开相册查看赞赏码", true);
        payBtn.setTextSize(15);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(50));
        blp.topMargin = dp(12);
        card.addView(payBtn, blp);
        payBtn.setOnClickListener(v -> onPayClick());

        TextView thanksBtn = Ui.tonal(this, "我已扫码支持，收下感谢", Ui.SURFACE_2, Ui.WHITE);
        thanksBtn.setTextSize(14);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(46));
        tlp.topMargin = dp(8);
        card.addView(thanksBtn, tlp);
        thanksBtn.setOnClickListener(v -> onThanksClick());
        if (!hasQr) {
            payBtn.setVisibility(View.GONE);
            thanksBtn.setVisibility(View.GONE);
        }

        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(12);
        root.addView(card, clp);
    }

    private void onPayClick() {
        final String amt = amountText();
        new AlertDialog.Builder(this)
                .setTitle("去相册扫码赞赏 " + amt)
                .setMessage("赞赏码也保存在相册中。打开相册后，用微信扫一扫，按 " + amt + " 赞赏即可。\n\n金额只是心意的参考，不合适就回来换一个。")
                .setPositiveButton("打开相册", (d, w) -> {
                    markDonated();
                    openGallery();
                })
                .setNegativeButton("再想想", null)
                .show();
    }

    private void onThanksClick() {
        final String amt = amountText();
        new AlertDialog.Builder(this)
                .setTitle("收下这份感谢")
                .setMessage("谢谢你愿意支持「轻盈」！\n\n如果你已经完成了捐赠，我会把这份心意记在本机（仅用于显示“已支持”，无法核验是否实际到账，也不涉及任何支付信息）。")
                .setPositiveButton("收下感谢", (d, w) -> markDonated())
                .setNegativeButton("取消", null)
                .show();
    }

    private void markDonated() {
        long now = System.currentTimeMillis();
        Prefs.setDonation(this, amount, now);
        showThankCard(amount, now);
        Ui.snackbar(this, "谢谢你的心意，愿你一切顺利。");
    }

    private void openGallery() {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "image/*");
            startActivity(i);
            return;
        } catch (Exception ignored) {
        }
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, MediaStore.Images.Media.EXTERNAL_CONTENT_URI));
            return;
        } catch (Exception ignored) {
        }
        Ui.snackbar(this, "没有找到相册应用，赞赏码就在上方，用微信扫一扫即可");
    }

    // ---------------- 感谢反馈 ----------------

    private void buildThankCard(LinearLayout root) {
        thankCard = Ui.col(this);
        thankCard.setBackground(Ui.roundStroke(0xFF1F3A2A, 0xFF2E5A42, 1, 20, this));
        thankCard.setPadding(dp(16), dp(14), dp(16), dp(14));
        thankCard.setVisibility(View.GONE);

        LinearLayout titleRow = Ui.row(this);
        ImageView heart = Ui.icon(this, R.drawable.ic_favorite, Ui.RED, 16);
        titleRow.addView(heart);
        TextView title = Ui.tv(this, "感谢你的心意", 15, Ui.WHITE, true);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.leftMargin = dp(8);
        titleRow.addView(title, tlp);
        thankCard.addView(titleRow);

        thankBodyTv = Ui.tv(this, "", 13, Ui.WHITE, false);
        thankBodyTv.setLineSpacing(dp(4), 1f);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = dp(8);
        thankCard.addView(thankBodyTv, blp);

        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(12);
        root.addView(thankCard, clp);
    }

    private void showThankCard(int amt, long time) {
        String when = new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(new Date(time));
        thankBodyTv.setText("谢谢你，愿你今天顺顺利利，心里也轻轻的、暖暖的。\n已记录你的心意：¥" + amt + " · " + when);
        thankCard.setVisibility(View.VISIBLE);
        if (heroTitle != null) heroTitle.setText("谢谢你，愿意支持一名学生开发者");
    }

    // ---------------- 捐赠说明 ----------------

    private void buildNotes(LinearLayout root) {
        LinearLayout card = Ui.col(this);
        card.setBackground(Ui.roundStroke(Ui.SURFACE, Ui.STROKE, 1, 20, this));
        card.setPadding(dp(16), dp(16), dp(16), dp(16));

        card.addView(Ui.tv(this, "捐赠说明", 13, Ui.WHITE, true));
        String[] notes = {
                "· 捐赠完全出于自愿，不解锁任何功能，也不影响后续更新与使用。",
                "· 这是个人之间的自愿赞赏（赠与），不属于经营性收款，也不是公开募捐，请勿理解为购买商品或服务。",
                "· 款项主要用于补贴开发与测试占用的课余时间，以及后续新机型、新系统的适配。",
                "· 微信赞赏码长期有效、默认展示昵称或头像而非实名，单笔限额以微信支付规则为准。",
                "· 个人赞赏，无法开具发票，也不支持退款，请量力而行。",
                "· 捐赠记录只保存在本机（无法核验是否实际到账），应用不会上传或收集任何支付信息。",
                "· 未成年人请在监护人知情同意后操作。"
        };
        for (String n : notes) {
            TextView t = Ui.tv(this, n, 12, Ui.WHITE, false);
            t.setLineSpacing(dp(3), 1f);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(8);
            card.addView(t, lp);
        }

        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(12);
        root.addView(card, clp);

        TextView foot = Ui.tv(this, "谢谢你，让轻盈变得更有意义。", 12, Ui.WHITE, false);
        foot.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        flp.topMargin = dp(18);
        root.addView(foot, flp);
    }
}
