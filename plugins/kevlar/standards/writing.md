# Writing documentation

These rules apply to every page of documentation: READMEs, guides, design documents, decision records and API descriptions. The sections "Words" and "Sentences" also apply to code comments, commit messages, pull requests and the messages that a program prints. [java/documentation.md](java/documentation.md) has more rules for Javadoc.

The goal is that a reader who is new to the project understands each sentence the first time.

The rules on words are for English. If the project writes its documentation in another language, use that language and apply the same ideas.

## Content

- Start a page with what it is about. Say who needs it if that is not obvious. Leave out introductions that only announce what follows, and summaries that repeat it.
- Write what the reader needs to know or do. Leave out what they can easily see in the code. Keep the page as short as its content allows.
- Explain each fact in one place, and link to it from the other pages.
- Describe the current state. The history belongs in the commit messages. This does not apply to a changelog, a decision record, a design document or a plan.
- Give the reason for a rule that a reader could question. One short sentence is usually enough.
- Check every command, option, path, property and name against the code before you write it.
- Describe behavior, and refer to files and modules. Mention a class or a method of the project only if the reader needs to find it, because no tool reports a name that is out of date.

## Words

- **Use the usual technical term.** Do not replace it with a paraphrase, even to sound simpler. Write "immutable", "transaction", "timeout" or "idempotent" if that is what you mean.
- **Use common words.** Write "use" instead of "leverage".
- **Use the same word for the same part of the project** on every page. If something is called an "order" once, do not call it a "purchase" later.
- **Do not invent terms.** If you need a term that the reader may not know, explain it the first time you use it.
- **Do not use metaphors**, such as "code smell", "seam", "lives in" or "load-bearing". Say what happens.
- **Use verbs that describe the action.** A service "stores", "deletes" or "returns". It does not "know", "want" or "promise".
- **Leave out words that add no information**, such as "simply", "just", "robust", "seamless", "powerful" and "crucial".

## Sentences

- Write complete sentences with a subject and a verb. In a list or a table, short fragments are fine if they all have the same form.
- If the reader needs to know who or what acts, name it: "The scheduler deletes the file" instead of "The file is deleted".
- Express one idea per sentence. Do not add a second idea after a dash or a semicolon.
- Give instructions in the imperative: "Run the tests before you commit".
- Put the condition first if the reader must know it before they act: "If the build fails, run it again without `-q`".
- State a reason with "because", and a purpose with "to" or "so that".
- Say what to do. Add what not to do only if the reader is likely to do it. Avoid the pattern "It is X, not Y".
- Do not write slogans or build up to a surprise. A sentence that sounds clever is usually harder to understand.
- Do not use em-dashes.

| Rule | Avoid | Write |
| --- | --- | --- |
| Usual technical term | A price that never moves after creation | An immutable price |
| No metaphors | The mapper is the seam between both worlds. | The mapper converts entities to responses. |
| Complete sentences | Not after each change, nor before each commit. | You do not need to run the load test after each change. |
| One idea per sentence | Caching is off: `CacheConfig` enables it per profile. | The cache is off by default. A profile can enable it in `CacheConfig`. |
| Name what acts | When it stops, nothing was sent. | If the job stops, it has not sent any message. |

## Structure

- **Choose headings that describe the content**, so that a reader can find a topic from the headings alone. Write "Restore a backup" instead of "When things go wrong".
- **Choose the format that fits the content:** a numbered list for steps, a bullet list for independent items, a table to compare items by the same properties, and paragraphs for an explanation.
- **Give an example** if a rule or a command is hard to describe. Put commands and code in code blocks that the reader can copy.
- **Split a long list item** into sub-items or a paragraph of its own.

## Decision records

If the project keeps decision records (ADRs), write one for a decision that is expensive to reverse or that a reader will question: a framework, a database, a module boundary, a security rule.

- Follow the project's template and numbering. Without one, use "Context", "Decision" and "Consequences".
- Name the options that you rejected, with the reason.
- Do not rewrite an accepted record. Write a new one that replaces it, and link both.

## When you edit a page

- Follow the existing structure and terms of the page, unless they are what you want to change.
- If you only want to improve the wording, keep the meaning. Requirements, conditions, exceptions and numbers must stay the same. Words such as "must", "should" and "may" must keep the same strength.
- If you rename a heading, update the links to it.
- Read the page again from the start, as a new reader would. Rewrite each sentence that you have to read twice.
