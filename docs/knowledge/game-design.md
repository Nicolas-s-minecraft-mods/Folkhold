# Game design of a living world

This page gives the rules for the systems that the player feels over many hours: the goals, the quests, the
reputation, the raids and the first hour. The rules of the mod are in [`design.md`](../design.md). The marks **[S]**,
**[M]** and **[P]** are in the [README](README.md#how-to-read-a-rule).

## The 6 rules with the most effect

1. **Show the effect of the player in the world,** not only in a number: a repaired house, a full market, a greeting.
   **[P]**
2. **Tell the cause with each change:** "−10 with Ashmark: the caravan did not arrive". **[P]**
3. **Teach at the moment of the need.** A context hint works better than a page of text in a complex game. **[S]**
4. **Make a quest answer a need that the player can see.** **[P]**
5. **Alternate pressure and rest.** A raid after a raid makes the player tired, not afraid. **[S]** for the
   alternation
6. **Give a choice with 2 good answers.** **[P]**

## Needs of the player

Self-determination theory names 3 needs. The theory says that a game that fills them keeps its players. **[S]** The
authors of the review also write that the link between a design and these needs has little proof. Thus use the table
as a list of questions, not as a law.

| Need | Question | In Folkhold |
|---|---|---|
| Competence: my actions have an effect | Do I see the effect now, after some minutes and after some days? | A sound and a number at the delivery, then the builder who uses the wood, then a new house |
| Autonomy: I choose | Can I reach the goal in 2 or 3 ways? | Reputation by trade, by defense, by quests or by building |
| Relatedness: I matter to somebody | Does a person of the village know me? | A villager who names my last action, the captain who waits for me at the gate |

The examples are proposals. **[P]** Give the feedback on 3 scales of time: for each action, for a series of good
actions, and for the total progress. **[S]**

## Quests

- **Start from the state of the world.** The mod has real stocks, real sites and real caravans. Most generated quests
  of other games do not have this. Show the link: the shelf is empty before, and full after. **[P]**
- **Give the quest to a person who fits it.** A job quest from an innkeeper feels natural. The same quest from any
  person feels mechanical. **[S]**
- **Fewer, larger quests.** Players of a well-known game asked for fewer filler quests. **[S]** 1 quest with a trace
  in the village is better than 3 deliveries. **[P]**
- **Realistic is not always fun.** A designer removed a realistic reaction because it always ended in the same bad
  result. **[S]** Test a rule in play, then keep it or remove it.
- **Limit what can repeat.** Add a delay or a condition to each automatic event. **[S]** The share of 60 % for one
  type of offer is such a limit.
- **Change the shape, not the item.** "Bring 16 wheat" and "bring 16 iron" are the same quest. These changes make
  another quest: a limited time, a choice between 2 villages, a dangerous place, a person to bring, a thing to build.
  **[P]**
- **Write the reason in 1 sentence of a person.** "The bridge is down since the storm. We need oak before the market
  day." **[P]** Write several texts for each case, because the player sees each one many times. **[S]**
- **A failure is a story.** The village tells what happened and offers a way to repair it. **[P]**

## Reputation

- 2 values tell more than 1 value. Tyranny has favor and wrath for each faction: a faction can be grateful and angry
  at the same time. **[S]** With 1 value from −1000 to +1000, a player who helps and steals looks like a player who
  did nothing.
- With no change of the data, the screen can show this: the 3 last good actions and the 3 last bad actions, each with
  its number. **[P]**
- Do not judge the player. Each faction judges with its own values. **[S]** An action can please one culture and shock
  another. **[P]**
- Tell the next step: "You have 164. At 200 you are a friend, with lodging and better prices." **[P]**
- Each tier changes something that the player sees with no screen: the greeting, an open gate, a guard who walks with
  the player. **[P]**
- Show the spread. An action for Ashmark also changes the enemies of Ashmark. When the player does not know this, the
  change looks random. **[P]**

## Raids and events

- Use a cycle: build-up, peak, release. The classic storyteller of RimWorld gives a rising curve with time to breathe
  between 2 pushes. **[S]**
- Change the force with the recent losses. In RimWorld, a value grows with the time and goes down when the colony has
  damage. The next threat follows this value. **[S]**
- Let the player choose the difficulty with clear names, and give the number behind each name. **[S]**
- **Warn before the damage:** smoke on the horizon, the bell, a scout who runs to the gate. The time between the first
  sign and the first hit is long enough to walk back from the near fields. **[P]**
- **Tell the odds.** The table of the raid levels and the village sizes in `design.md` is a good rule for the player
  also. A guard can say it: "They are too many for us alone." **[P]**
- **Show the cost after the raid:** broken gates, wounded guards, builders at work. Then the repair is the next goal.
  **[P]**
- A village that falls while the player is away needs a message and a trace, or the player thinks that it is a bug.
  **[P]**

## The first hour

An experiment with more than 45,000 players of 3 games tested the effect of tutorials. In the 2 simple games, the
tutorials changed almost nothing. In the most complex game, hints in the context gave 75 % more completed levels and
29 % more play time than no tutorial. **[S]** Folkhold is a complex addition to a known game. Thus it needs hints for
its own rules, and no hint for Minecraft. **[P]**

- Let the player do the action, 1 time, in place of a text. **[S]**
- Teach 1 rule at a time, and the complex rules later. **[S]**
- Use few words, and do not stop the game. **[S]**
- Give a hint only to a player who needs it. Useless messages teach the player to ignore all the messages. **[S]**
- Use what the player knows: the emerald, the bell and the villager keep their vanilla meaning. **[S]** for the rule

A proposal for the order of the hints. **[P]** Each hint appears one time, when its condition is true.

| Condition | Hint |
|---|---|
| First view of a palisade | A guard speaks: weapons are allowed, theft is not |
| First step on a plaza | The quest board has a glow or a person next to it |
| First stop near a worker | The worker names the goods that the village needs |
| First evening in a village | The innkeeper offers a bed |
| First bell | A villager says where to hide and where to help |
| First change of tier | A toast with the 2 new rights |

- Keep all the hints in the journal, on a page that the player can search. Crusader Kings III makes the pages of its
  encyclopedia from the files of the game, thus the numbers stay correct. **[S]**

## Checklist for a new system

1. I can say in 1 sentence what the player decides, and why the 2 answers are both good.
2. The player sees the effect in the world with no screen.
3. Each change of a number has a cause in words, in English and in French.
4. The system has a limit against repetition, and a rest after a peak.
5. A player who ignores the system loses nothing that he did not choose to risk.
6. A new player meets the system with 1 hint, at the moment of the need.
7. A test or a playtest gives the values. The pull request tells which ones are only estimates.

## Sources

| Source | Used for |
|---|---|
| [Self-determination theory and games research](https://arxiv.org/html/2405.12639v1) | The 3 needs, the scales of feedback, the limits of the proof |
| [GamesBeat: the Radiant Story of Skyrim](https://gamesbeat.com/bethesdas-nesmith-reflects-on-the-difficult-birth-of-skyrims-radiant-story-system/) | Generated quests |
| [PC Gamer: the reputation of Tyranny](https://pcgamer.com/tyranny-has-a-brilliant-answer-to-broken-morality-meters-in-rpgs) | 2 values for each faction, no judgment |
| [RimWorld Wiki: storytellers](https://rimworldwiki.com/wiki/AI_Storytellers) | Cycle, adaptation, difficulty |
| [Andersen et al., CHI 2012: tutorials](https://grail.cs.washington.edu/projects/game-abtesting/chi2012/chi2012.pdf) | Effect of the tutorials |
| [George Fan: 10 tips for tutorials](https://gamedeveloper.com/design/gdc-2012-10-tutorial-tips-from-i-plants-vs-zombies-i-creator-george-fan) | Rules of the first hour |
| [Crusader Kings III: tooltips and tutorials](https://admin-forum.paradoxplaza.com/forum/developer-diary/ck3-dev-diary-16-tutorials-and-tooltips-and-encyclopedias-oh-my.1345581) | Encyclopedia from the game files |
