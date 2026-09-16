module bourbon.compiler.cli {

    requires org.jspecify;
    requires bourbon.compiler;
    requires info.picocli;
    requires org.jline.terminal;
    requires org.jline.reader;

    exports org.bourbon.compiler.cli;

    opens org.bourbon.compiler.cli to info.picocli;
}
