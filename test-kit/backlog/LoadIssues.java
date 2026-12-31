// Loads CatTree's backlog into GitHub Issues: 19 labels, 12 milestones and 142 issues, in order.
//
//     java test-kit/backlog/LoadIssues.java                    shows what it would do, and changes nothing
//     java test-kit/backlog/LoadIssues.java --go               does it, in about five minutes
//
// The twelve issues for the browser came later, so they have a command of their own. It also gives eight older
// issues their new text, unless you've changed them yourself:
//
//     java test-kit/backlog/LoadIssues.java --browser          shows what it would do, and changes nothing
//     java test-kit/backlog/LoadIssues.java --browser --go     does it, in half a minute
//
// Run it in the project's root folder. The 142 have to be there before your first pull request. Issues and pull requests share one
// counter, so in a new repository CAT-17 becomes #17. If it stops halfway, start it again: it asks GitHub
// what is there already, and goes on after that.
//
// It needs GitHub's command line tool: brew install gh (or winget install --id GitHub.cli), then gh auth login.

final Path backlog = Path.of("test-kit", "backlog");
final String repo = "repos/{owner}/{repo}";              // gh fills in the repository of this folder

record Issue(int number, String title, List<String> labels, String milestone, String body) { }

void main(String[] args) throws Exception {
    if (!Files.isDirectory(backlog)) stop("I can't find " + backlog + ". Run me in the folder that holds pom.xml.");
    try {
        boolean go = List.of(args).contains("--go");
        if (List.of(args).contains("--browser")) browser(go);
        else run(go);
    } catch (GhFailed ex) {
        stop("GitHub's tool stopped with this message:\n" + ex.getMessage() + "\nOnce that's repaired, start me again. I'll go on where I stopped.");
    }
}

void run(boolean go) throws Exception {
    List<Issue> issues = readIssues("issues");
    String name = nameOfRepository();
    int there = countLoaded(issues);

    IO.println("Repository:  " + name);
    IO.println("Loaded:      " + there + " of " + issues.size() + " issues");
    if (!go) {
        IO.println("Still to do: " + (issues.size() - there) + " issues, and the labels and milestones that they need");
        IO.println("Nothing has been changed. Add --go to do it.");
        return;
    }
    createLabels();
    Map<String, String> milestones = createMilestones();
    load(issues, there, milestones);
    IO.println("Done. Have a look: gh issue list --label \"sprint 1\"");
}

/** Loads the twelve issues JS 1 to JS 12. GitHub gives them the next free numbers. */
void browser(boolean go) throws Exception {
    List<Issue> issues = readIssues("browser");
    if (countLoaded(readIssues("issues")) < 142) stop("The backlog comes first: java test-kit/backlog/LoadIssues.java --go");
    Map<String, String> numbers = numbersByKey();
    List<Issue> missing = issues.stream().filter(issue -> !numbers.containsKey(key(issue))).toList();

    IO.println("Repository:  " + nameOfRepository());
    IO.println("Loaded:      " + (issues.size() - missing.size()) + " of " + issues.size() + " issues for the browser");
    if (!go) {
        missing.forEach(issue -> IO.println("  new:       " + issue.title()));
        renewTexts(false);
        IO.println("Nothing has been changed. Add --browser --go to do it.");
        return;
    }
    if (!missing.isEmpty()) {
        for (String[] label : table("labels.txt")) {
            if (label[0].equals("browser")) gh("label", "create", label[0], "--color", label[1], "--description", label[2], "--force");
        }
        Map<String, String> milestones = createMilestones();
        int failures = 0;
        while (!missing.isEmpty()) {
            Issue issue = missing.getFirst();
            try {
                create(issue, milestones.get(issue.milestone()));
                IO.println("  loaded:    " + issue.title());
                missing = missing.subList(1, missing.size());
                failures = 0;
                Thread.sleep(1_200);
            } catch (GhFailed ex) {
                if (++failures > 5) throw ex;
                IO.println("GitHub said no: " + ex.getMessage());
                IO.println("I'll wait for a minute, and then go on.");
                Thread.sleep(60_000);
                Map<String, String> now = numbersByKey();     // perhaps the issue is there, and only the answer got lost
                missing = missing.stream().filter(left -> !now.containsKey(key(left))).toList();
            }
        }
    }
    renewTexts(true);
    IO.println("");
    IO.println("Send these lines to Claude, and the cards on your board get their numbers:");
    Map<String, String> all = numbersByKey();
    issues.forEach(issue -> IO.println(key(issue) + " = #" + all.get(key(issue))));
}

/** "JS 4 · Sign up, and come back to where I was" has the key "JS 4". You may change the words after it. */
String key(Issue issue) {
    return issue.title().split(" · ")[0];
}

Map<String, String> numbersByKey() throws Exception {
    Map<String, String> numbers = new HashMap<>();
    gh("api", "--paginate", repo + "/issues?state=all&per_page=100&sort=created&direction=asc", "--jq", ".[] | [.number, .title] | @tsv")
            .lines().map(line -> line.split("\t", 2)).forEach(issue -> numbers.putIfAbsent(issue[1].split(" · ")[0], issue[0]));
    return numbers;
}

/** changed.txt names the issues whose text is new, each with the fingerprints of its older texts. A text that you've changed stays yours. */
void renewTexts(boolean go) throws Exception {
    List<Issue> issues = readIssues("issues");
    for (String[] line : table("changed.txt")) {
        Issue issue = issues.get(Integer.parseInt(line[0]) - 1);
        String now = tidy(gh("api", repo + "/issues/" + line[0], "--jq", ".body"));
        if (now.equals(tidy(issue.body()))) continue;
        if (!List.of(line[1].split(" ")).contains(fingerprint(now))) {
            IO.println("  yours:     #" + line[0] + " has a text of your own, so I leave it alone. My new one is in issues/CAT-" + String.format("%03d", issue.number()) + ".md");
        } else if (go) {
            gh("api", "--method", "PATCH", repo + "/issues/" + line[0], "-F", "body=" + inFile(issue.body()), "--jq", ".number");
            IO.println("  new text:  #" + line[0] + "  " + issue.title());
        } else {
            IO.println("  new text:  #" + line[0] + "  " + issue.title());
        }
    }
}

String tidy(String text) {
    return text.replace("\r\n", "\n").strip();
}

String fingerprint(String text) throws Exception {
    return HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
}

String nameOfRepository() throws Exception {
    return gh("repo", "view", "--json", "nameWithOwner", "--jq", ".nameWithOwner");
}

/** Creates the issues one after the other. GitHub allows about 80 new things per minute and 500 per hour. */
void load(List<Issue> issues, int there, Map<String, String> milestones) throws Exception {
    int next = there;
    int failures = 0;
    while (next < issues.size()) {
        Issue issue = issues.get(next);
        try {
            int number = Integer.parseInt(create(issue, milestones.get(issue.milestone())));
            if (number != issue.number()) {
                stop(issue.title() + " became #" + number + ". Something else has taken a number in between, so I stopped.");
            }
            IO.println("#" + number + "  " + issue.title());
            next++;
            failures = 0;
            Thread.sleep(1_200);
        } catch (GhFailed ex) {
            // Did GitHub refuse the issue, or did only the answer get lost? Don't guess: wait, and ask what is there.
            if (++failures > 5) throw ex;
            IO.println("GitHub said no: " + ex.getMessage());
            IO.println("I'll wait for a minute, and then go on.");
            Thread.sleep(60_000);
            next = countLoaded(issues);
        }
    }
}

String create(Issue issue, String milestone) throws Exception {
    List<String> command = new ArrayList<>(List.of("api", "--method", "POST", repo + "/issues",
            "-F", "title=" + inFile(issue.title()), "-F", "body=" + inFile(issue.body()), "-F", "milestone=" + milestone, "--jq", ".number"));
    for (String label : issue.labels()) command.addAll(List.of("-f", "labels[]=" + label));
    return gh(command.toArray(String[]::new));
}

/** Text goes to gh in a file, as @path. On a command line, some systems would turn every “ and · into a question mark. */
String inFile(String text) throws IOException {
    Path file = Files.createTempFile("cattree", ".txt");
    file.toFile().deleteOnExit();
    Files.writeString(file, text);
    return "@" + file;
}

/** How many issues are in the repository already? They must be ours, in order, from CAT-1 on. */
int countLoaded(List<Issue> issues) throws Exception {
    String answer = gh("api", "--paginate", repo + "/issues?state=all&per_page=100&sort=created&direction=asc", "--jq", ".[].title");
    List<String> titles = answer.lines().toList();
    for (int i = 0; i < titles.size(); i++) {
        String key = "CAT-" + (i + 1) + " ";
        if (i >= issues.size()) return issues.size();             // everything is loaded, and your own issues come after ours
        if (!titles.get(i).startsWith(key)) {
            stop("Number " + (i + 1) + " in this repository is \"" + titles.get(i) + "\", and not " + key.strip() + ".\n"
                    + "The keys can only match GitHub's numbers in a repository without other issues or pull requests.");
        }
    }
    return titles.size();
}

void createLabels() throws Exception {
    for (String[] label : table("labels.txt")) {
        gh("label", "create", label[0], "--color", label[1], "--description", label[2], "--force");
    }
    IO.println("Labels are ready.");
}

Map<String, String> createMilestones() throws Exception {
    Map<String, String> numbers = new HashMap<>();
    gh("api", repo + "/milestones?state=all&per_page=100", "--jq", ".[] | [.number, .title] | @tsv")
            .lines().map(line -> line.split("\t")).forEach(m -> numbers.put(m[1], m[0]));
    for (String[] milestone : table("milestones.txt")) {
        if (numbers.containsKey(milestone[0])) continue;
        List<String> command = new ArrayList<>(List.of("api", "--method", "POST", repo + "/milestones",
                "-F", "title=" + inFile(milestone[0]), "-F", "description=" + inFile(milestone[2]), "--jq", ".number"));
        if (milestone[1].startsWith("20")) command.addAll(List.of("-f", "due_on=" + milestone[1] + "T12:00:00Z"));
        numbers.put(milestone[0], gh(command.toArray(String[]::new)));
    }
    IO.println("Milestones are ready.");
    return numbers;
}

/** One file for each issue: three lines about it, a line with ---, and then its text. */
List<Issue> readIssues(String folder) throws IOException {
    List<Issue> issues = new ArrayList<>();
    try (Stream<Path> files = Files.list(backlog.resolve(folder))) {
        for (Path file : files.filter(f -> f.toString().endsWith(".md")).sorted().toList()) {
            String[] parts = Files.readString(file).replace("\r\n", "\n").split("\n---\n", 2);
            Map<String, String> head = new HashMap<>();
            parts[0].lines().map(line -> line.split(": ", 2)).forEach(field -> head.put(field[0], field[1]));
            issues.add(new Issue(issues.size() + 1, head.get("title"), List.of(head.get("labels").split(", ")), head.get("milestone"), parts[1]));
        }
    }
    return issues;
}

List<String[]> table(String file) throws IOException {
    return Files.readAllLines(backlog.resolve(file)).stream().filter(line -> !line.isBlank()).map(line -> line.split(" \\| ", 3)).toList();
}

static class GhFailed extends Exception {
    GhFailed(String message) { super(message); }
}

/** Runs one gh command and returns what it prints. */
String gh(String... arguments) throws Exception {
    List<String> command = new ArrayList<>(List.of("gh"));
    command.addAll(List.of(arguments));
    Path errors = Files.createTempFile("gh", ".txt");
    try {
        Process process = new ProcessBuilder(command).redirectError(errors.toFile()).start();
        process.getOutputStream().close();
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip();
        if (process.waitFor() != 0) throw new GhFailed(Files.readString(errors).strip());
        return output;
    } catch (IOException ex) {
        stop("I can't start gh. Install it, and then run: gh auth login");
        return null;
    } finally {
        Files.deleteIfExists(errors);
    }
}

void stop(String why) {
    IO.println(why);
    System.exit(1);
}
