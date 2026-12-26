package cn.suisheng.prompt;

public final class ScriptTest {
    static void check(Script script, String input, boolean complete, String remaining) {
        script.accept(input, complete);
        String actual = script.text.substring(script.position());
        if (!actual.equals(remaining))
            throw new AssertionError(input + " -> " + actual + " expected " + remaining);
    }

    public static void main(String[] args) throws Exception {
        Script s = new Script("欢迎大家，来到直播间。今天聊一聊手机拍摄。");
        check(s, "欢", false, s.text);
        check(s, "欢迎", false, "大家，来到直播间。今天聊一聊手机拍摄。");
        check(s, "欢迎大家", false, "来到直播间。今天聊一聊手机拍摄。");
        check(s, "欢迎大家", true, "来到直播间。今天聊一聊手机拍摄。");
        s.beginUtterance();
        check(s, "", true, "来到直播间。今天聊一聊手机拍摄。");
        check(s, "欢迎大家", false, "来到直播间。今天聊一聊手机拍摄。");
        check(s, "欢迎大家来", false, "到直播间。今天聊一聊手机拍摄。");
        check(s, "欢迎大家来到直播间", true, "今天聊一聊手机拍摄。");
        s.beginUtterance();
        check(s, "欢迎大家来到直播间", true, "今天聊一聊手机拍摄。");
        s.beginUtterance();
        check(s, "手机拍摄", true, "今天聊一聊手机拍摄。");
        check(s, "嗯今天聊一聊", false, "手机拍摄。");
        check(s, "嗯今天聊一聊手几拍摄", true, "");
        s.seek(s.starts.get(1));
        check(s, "来到直播间", true, "今天聊一聊手机拍摄。");
        s.seek(0);
        check(s, "外面的风真大", false, s.text);
        Script n = new Script("第2集，Android。");
        check(n, "第二集", true, "Android。");
        n.beginUtterance();
        check(n, "android", true, "");
        Script r = new Script("早上好，今天见。");
        check(r, "早上", false, "好，今天见。");
        check(r, "早上早上", false, "好，今天见。");
        check(r, "早上早上好", true, "今天见。");
        r.beginUtterance();
        check(r, "今田", false, "今天见。");
        check(r, "今天", false, "见。");
        check(r, "今天见", true, "");
        String passage = "跟着我的声音一起读。".repeat(20);
        check(new Script(passage), passage, true, "");
        Script single = new Script("好。开始吧。");
        check(single, "好", false, single.text);
        check(single, "好", true, "开始吧。");
        Script chunks = new Script("深入的分析，这一次。");
        check(chunks, "深", false, chunks.text);
        check(chunks, "深入地", false, chunks.text);
        check(chunks, "深入地分", false, "析，这一次。");
        check(chunks, "深入地分析", false, "这一次。");
        check(chunks, "深入地分析", true, "这一次。");
        check(chunks, "深入地分析这一次", true, "");
        Script repeats = new Script("谢谢你，谢谢你。");
        check(repeats, "谢谢你", false, "谢谢你。");
        check(repeats, "谢谢你", true, "谢谢你。");
        Script.loadSounds(new java.io.FileInputStream("../app/src/main/assets/syllables.bin"));
        Script live = new Script("在这里做个示范。接着讲拍摄。今天分享手机补光技巧。");
        check(live, "再这里作个示范", true, "接着讲拍摄。今天分享手机补光技巧。");
        live.beginUtterance();
        check(live, "谢谢大家的点赞", true, "接着讲拍摄。今天分享手机补光技巧。");
        live.beginUtterance();
        check(live, "今天分享手机", false, "补光技巧。");
        live.beginUtterance();
        check(live, "今天分享手机", true, "补光技巧。");
        check(live, "今天分享手机补光技巧", true, "");
        System.out.println("Script checks passed");
    }
}
