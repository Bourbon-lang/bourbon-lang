#MISE description="Build and run the JVM-based compiler"
#MISE depends=["ide-setup"]
bazel build //:bourbon_jvm
if ($args.Count -eq 0) {
  & bazel-bin/compiler/cli/bourbon_jvm.cmd repl
} else {
  & bazel-bin/compiler/cli/bourbon_jvm.cmd $args
}
