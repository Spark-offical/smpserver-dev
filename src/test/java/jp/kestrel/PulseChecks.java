package jp.kestrel;

import java.nio.file.Files;
import java.util.UUID;

public final class PulseChecks {
    private static void check(boolean valid) {
        if (!valid) throw new AssertionError("PULSE check failed");
    }

    public static void main(String[] args) throws Exception {
        var dir=Files.createTempDirectory("kestrel-pulse");
        var path=dir.resolve("pulse.json");
        var a=UUID.randomUUID();
        var b=UUID.randomUUID();
        try {
            var feed=new PulseFeed(path);
            check(PulseFeed.clean(null,140).isEmpty());
            check(PulseFeed.clean("  おはよう\n集合  ",140).equals("おはよう 集合"));
            check(PulseFeed.preview("🍎abc",2).equals("🍎…"));
            check(feed.publish(a,"A","x".repeat(141),null)==null);
            check(feed.publish(a,"A","\t \u200B",null)==null);
            var root=feed.publish(a,"A","テスト",null);
            var reply=feed.publish(b,"B","参加",root);
            check(!feed.delete(a,root,reply) && !feed.delete(b,root,root));
            feed.like(b,root,root);
            feed.like(a,root,reply);
            feed.like(a,root,reply);
            check(reply.likes().isEmpty());
            feed.flush();
            feed=new PulseFeed(path);
            root=feed.timeline(a).getFirst();
            check(root.likes().contains(b) && root.text().equals("テスト"));
            check(feed.timeline(b).isEmpty() && root.replies().size()==1);
            check(feed.delete(b,root,root.replies().getFirst()));
            check(feed.delete(a,root,root));
            check(feed.publish(b,"B","late reply",root)==null);
            for (int i=0;i<103;i++) feed.publish(a,"A","post "+i,null);
            check(feed.timeline(null).size()==100);
            check(feed.timeline(a).getFirst().text().equals("post 102"));
            System.out.println("PULSE checks passed");
        } finally {
            Files.deleteIfExists(path);
            Files.deleteIfExists(dir);
        }
    }
}
