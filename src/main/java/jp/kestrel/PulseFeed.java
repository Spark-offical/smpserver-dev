package jp.kestrel;

import com.google.gson.Gson;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.*;

/** Server-local public posts. Private phone messages never enter this store. */
final class PulseFeed {
    static final int LIMIT=140;
    record Post(UUID id,UUID author,String name,long time,String text,Set<UUID> likes,List<Post> replies) {
        Post(UUID author,String name,String text) {
            this(UUID.randomUUID(),author,name,System.currentTimeMillis(),text,new HashSet<>(),new ArrayList<>());
        }
    }

    private final Path file;
    private final Gson json=new Gson();
    private final List<Post> posts=new ArrayList<>();
    private boolean dirty;

    PulseFeed(Path file) throws IOException {
        this.file=file;
        if (Files.exists(file)) {
            Post[] saved=json.fromJson(Files.readString(file),Post[].class);
            if (saved==null) throw new IOException("Invalid PULSE data");
            posts.addAll(Arrays.asList(saved));
        }
    }

    // All updates run on the server thread. Coalesce bursts of likes before saving.
    void flush() throws IOException {
        if (!dirty) return;
        Files.createDirectories(file.getParent());
        Path tmp=file.resolveSibling(file.getFileName()+".tmp");
        Files.writeString(tmp,json.toJson(posts));
        Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
        dirty=false;
    }

    static String clean(String input,int limit) {
        if (input==null || input.length()>limit) return "";
        String text=input.replaceAll("[\\p{Cc}\\p{Z}]+"," ").replaceAll("[\\p{Cf}§]","").strip();
        return text.isBlank()?"":text;
    }

    static String preview(String text,int length) {
        if (text.codePointCount(0,text.length())<=length) return text;
        return text.substring(0,text.offsetByCodePoints(0,length-1))+"…";
    }

    List<Post> timeline(UUID author) {
        return posts.stream().filter(p->author==null || p.author.equals(author)).toList();
    }

    boolean contains(Post root,Post post) {
        return posts.contains(root) && (root==post || root.replies.contains(post));
    }

    Post publish(UUID author,String name,String input,Post root) {
        String text=clean(input,LIMIT);
        if (text.isEmpty() || root!=null && !posts.contains(root)) return null;
        var post=new Post(author,name,text);
        var list=root==null?posts:root.replies;
        list.addFirst(post);
        if (list.size()>(root==null?100:20)) list.removeLast();
        dirty=true;
        return post;
    }

    void like(UUID player,Post root,Post post) {
        if (!contains(root,post)) return;
        if (!post.likes.add(player)) post.likes.remove(player);
        dirty=true;
    }

    boolean delete(UUID player,Post root,Post post) {
        if (!player.equals(post.author) || !contains(root,post)) return false;
        (root==post?posts:root.replies).remove(post);
        dirty=true;
        return true;
    }
}
