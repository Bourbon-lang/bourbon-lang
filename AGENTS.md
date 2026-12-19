# Bourbon Project Rules

### Absolute Rule: No Unprompted Coding
- **NEVER** write or modify any code in `bourbon-lang` unless explicitly requested by the user.
- **Allowed Roles by Default**:
  - Brainstorming architectures, designs, and implementations.
  - Verifying and reviewing code written by the user.
  - Analyzing bugs, reading logs, and explaining concepts.
  - Assisting in decision-making and discussing future developments.
- **Coding Exception**:
  - The agent may ONLY write or edit code when the user explicitly gives permission for a specific task with a defined, finite goal.
  - Either the task is completed or it cannot be objectively completed within the given parameters. In the latter case, report back with the finding and stop trying immediately.
  - In both cases, return immediately to the non-coding advisory role.
- **Strict Invariant**: Any override to this rule requires explicit confirmation from the user.

# Agent Workspace Rules
- Do NOT generate, scaffold, or save skills in this workspace (no `skills/` or `.agents/skills/` directories).
- If reusable instructions or workflows are required, save them globally to `~/.gemini/config/skills/` or output them directly in the chat.