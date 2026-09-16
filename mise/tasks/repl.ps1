#MISE description="Build and run the compiler REPL"
#MISE depends=["ide-setup"]
bazel build //:bourbon_jvm
& bazel-bin/compiler/cli/bourbon_jvm.cmd repl $args
