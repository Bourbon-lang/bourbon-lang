module bourbon.compiler {

    requires org.jspecify;
    requires java.management;

    exports org.bourbon.compiler;

    exports org.bourbon.compiler.effects;
    exports org.bourbon.compiler.effects.io;
    exports org.bourbon.compiler.literal;
    exports org.bourbon.compiler.diagnostic;
    exports org.bourbon.compiler.diagnostic.code;
    exports org.bourbon.compiler.advisory;
    exports org.bourbon.compiler.consultant;

    uses org.bourbon.compiler.effects.EffectsProvider;
    provides org.bourbon.compiler.effects.EffectsProvider
            with org.bourbon.compiler.effects.io.SystemIoEffects;
}
