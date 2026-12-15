package com.getjobs.worker.boss;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.PlaywrightException;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** 岗位详情 → 已沟通确认框 → 聊天页。不在此处输入或发送消息。 */
@Slf4j
final class BossChatNavigator implements AutoCloseable {
    static final String INPUT = "div#chat-input.chat-input[contenteditable='true'], textarea.input-area";
    // 2026-10-21 从真实 Boss 页面 DOM 采集确认：两个沟通入口都可能出现此通知框。
    static final String GREET_CONFIRM = ".greet-boss-dialog:visible .greet-boss-footer a.sure-btn";
    // 首次沟通的打招呼弹框本体与其确认按钮（按钮文字不是「继续沟通」，需单独接管）。
    static final String GREET_DIALOG = ".greet-boss-dialog:visible";
    static final String GREET_SURE_BTN = ".greet-boss-footer a.sure-btn, .greet-boss-footer button";
    // 先定位可见的“留在此页”，再取同时包含两个按钮的最近共同祖先。
    // 排除 body/html，不能退化为全页面点击同名的岗位按钮。
    static final String STAY = ":text-is('留在此页'):visible";
    static final String CONFIRM_CONTAINER =
            "xpath=ancestor::*[not(self::body or self::html) and .//*[normalize-space(.)='继续沟通']][1]";

    record Chat(Page page, Locator input, boolean repeat) {}

    private final Page origin;
    private final List<Page> popups = new ArrayList<>();
    private final Consumer<Page> popupListener = popups::add;

    BossChatNavigator(Page origin) {
        this.origin = origin;
        origin.onPopup(popupListener);
    }

    Chat open(Locator button, boolean repeat, boolean allowRepeat, Supplier<Boolean> stop, long timeoutMs, String sayHi) {
        if (stop != null && Boolean.TRUE.equals(stop.get())) return null;
        if (repeat && !allowRepeat) return null;
        long deadline = System.nanoTime() + timeoutMs * 1_000_000L;
        String entryUrl = origin.url();
        try {
            button.click(new Locator.ClickOptions().setTimeout(Math.min(timeoutMs, 5_000)));
        } catch (PlaywrightException navigationError) {
            log.debug("点击岗位按钮时发生页面切换，继续检查聊天入口：{}", navigationError.getMessage());
        }
        // 弹框只在点击后的1秒内检测；聊天页面加载仍使用独立的总超时。
        long confirmationDeadline = Math.min(deadline, System.nanoTime() + 1_000_000_000L);
        // 首次打招呼弹框需要先改写预填文案再确认，多给一点时间。
        long greetDeadline = Math.min(deadline, System.nanoTime() + 3_000_000_000L);
        Page confirmationPage = null;
        String confirmationUrl = null;
        boolean confirmed = false;
        while (System.nanoTime() < deadline) {
            if (stop != null && Boolean.TRUE.equals(stop.get())) return null;
            List<Page> candidates = new ArrayList<>(popups);
            if (candidates.stream().allMatch(Page::isClosed)) candidates.add(origin);
            for (Page candidate : candidates) {
                if (candidate.isClosed()) continue;
                try {
                    Locator confirmation = !confirmed && System.nanoTime() < confirmationDeadline
                            ? findConfirmation(candidate) : null;
                    if (confirmation != null) {
                        // “已向BOSS发送消息”也是首次打招呼的结果通知，不能据此改成旧会话。
                        if (!confirmed) {
                            confirmationPage = candidate;
                            confirmationUrl = candidate.url();
                            // 每次只点击一次；弹框仍在或跳转未完成时继续等待，不能发送。
                            confirmed = true;
                            long remainingMs = (confirmationDeadline - System.nanoTime()) / 1_000_000L;
                            if (remainingMs <= 0) continue;
                            try {
                                confirmation.click(new Locator.ClickOptions().setTimeout(remainingMs));
                            } catch (PlaywrightException clickError) {
                                log.warn("弹框确认未在1秒检测窗口内完成，跳过当前岗位");
                                return null;
                            }
                            log.info("已点击已沟通确认框内的【继续沟通】，等待聊天页跳转");
                        }
                        continue;
                    }
                    // 首次沟通的打招呼弹框：Boss 会预填账号预设的打招呼语，直接点确认发出去的就是
                    // Boss 软件里那条，而不是页面上配置的。这里先把预填文案改写成 sayHi 再确认。
                    if (!confirmed && System.nanoTime() < greetDeadline
                            && handleGreetDialog(candidate, sayHi)) {
                        confirmed = true;
                        confirmationPage = candidate;
                        confirmationUrl = candidate.url();
                        continue;
                    }
                    if (confirmed && candidate == confirmationPage && candidate.url().equals(confirmationUrl)) {
                        continue;
                    }
                    if (repeat && candidate == origin && candidate.url().equals(entryUrl)) continue;
                    // 每轮新建定位器，避免导航后继续使用旧 frame 的输入框。
                    Locator input = candidate.locator(INPUT).first();
                    if (input.isVisible() && input.isEditable(new Locator.IsEditableOptions().setTimeout(500))) {
                        return new Chat(candidate, input, repeat);
                    }
                } catch (PlaywrightException navigationError) {
                    log.debug("聊天页正在切换，继续等待：{}", navigationError.getMessage());
                }
            }
            Page pump = !origin.isClosed() ? origin : popups.stream().filter(p -> !p.isClosed()).findFirst().orElse(null);
            if (pump == null) return null;
            try {
                pump.waitForTimeout(100);
            } catch (PlaywrightException navigationError) {
                log.debug("等待聊天页时页面已切换：{}", navigationError.getMessage());
            }
        }
        log.warn("等待聊天页超时，未发送消息；请检查是否存在未识别的弹框");
        return null;
    }

    private Locator findConfirmation(Page page) {
        Locator greetConfirm = page.locator(GREET_CONFIRM);
        if (greetConfirm.count() == 1 && greetConfirm.isVisible()
                && "继续沟通".equals(greetConfirm.textContent().trim())) return greetConfirm;
        Locator stays = page.locator(STAY);
        for (int i = 0; i < stays.count(); i++) {
            Locator container = stays.nth(i).locator(CONFIRM_CONTAINER);
            Locator confirm = container.getByText("继续沟通", new Locator.GetByTextOptions().setExact(true));
            if (confirm.count() == 1 && confirm.isVisible()) return confirm;
        }
        return null;
    }

    /**
     * 接管首次沟通的打招呼弹框。
     * <p>
     * Boss 点击「立即沟通」后会弹出 {@code .greet-boss-dialog}，里面预填的是账号预设的打招呼语
     * （在 Boss App / 网页个人设置里配的那条），点确认就直接发送。修复前这里完全不处理该弹框，
     * 于是发出去的是 Boss 预设文案，而不是页面上配置的 sayHi。
     * <p>
     * 处理方式：先把弹框里的可编辑元素改写成 sayHi，再点确认按钮。找不到可编辑元素时仍然点确认
     * —— 至少不让弹框卡住后续流程，并记一条 WARN 便于核对真实 DOM 结构。
     *
     * @return true 表示弹框已处理（已点确认）
     */
    private boolean handleGreetDialog(Page page, String sayHi) {
        Locator dialog = page.locator(GREET_DIALOG);
        if (dialog.count() == 0) return false;
        Locator sureBtn = dialog.first().locator(GREET_SURE_BTN);
        if (sureBtn.count() == 0) return false;
        // 「继续沟通」弹框由 findConfirmation 处理，这里只接管首次打招呼。
        if ("继续沟通".equals(safeText(sureBtn.first()))) return false;

        if (sayHi != null && !sayHi.isEmpty()) {
            Locator editable = dialog.first()
                    .locator("textarea, input[type='text'], [contenteditable='true']");
            if (editable.count() > 0) {
                try {
                    editable.first().fill(sayHi, new Locator.FillOptions().setTimeout(3_000));
                    log.info("已把打招呼弹框的预填文案改写为配置的打招呼语（{} 字）", sayHi.length());
                } catch (Throwable fillError) {
                    try {
                        editable.first().evaluate("(el, msg) => {"
                                + " const tag = el.tagName.toLowerCase();"
                                + " if (tag === 'textarea' || tag === 'input') { el.value = msg; }"
                                + " else { el.innerText = msg; }"
                                + " el.dispatchEvent(new Event('input', { bubbles: true }));"
                                + "}", sayHi);
                        log.info("已通过脚本把打招呼弹框的预填文案改写为配置的打招呼语");
                    } catch (Throwable fallbackError) {
                        log.warn("打招呼弹框文案改写失败，将按 Boss 预填内容发送：{}", fallbackError.getMessage());
                    }
                }
            } else {
                log.warn("打招呼弹框内未找到可编辑元素，无法改写预填文案；请核对弹框 DOM 结构");
            }
        }

        try {
            sureBtn.first().click(new Locator.ClickOptions().setTimeout(3_000));
            log.info("已点击打招呼弹框的确认按钮，等待聊天页跳转");
            return true;
        } catch (PlaywrightException clickError) {
            log.warn("打招呼弹框确认按钮点击失败：{}", clickError.getMessage());
            return false;
        }
    }

    private static String safeText(Locator locator) {
        try {
            String text = locator.textContent();
            return text == null ? "" : text.trim();
        } catch (PlaywrightException e) {
            return "";
        }
    }

    @Override
    public void close() {
        origin.offPopup(popupListener);
        // 只清理由当前岗位点击产生的新窗口，不影响其他招聘平台标签页。
        for (Page popup : popups) closePage(popup);
        closePage(origin);
    }

    private void closePage(Page page) {
        try {
            if (!page.isClosed()) page.close();
        } catch (PlaywrightException error) {
            log.debug("关闭本轮聊天页失败：{}", error.getMessage());
        }
    }
}
