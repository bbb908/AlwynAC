# An anticheat addon made the right way
We've tested the addon over tons of clients and over multiple legit people (I even started a small PvP server to ensure everything falsed as little as possible)! This anticheat has been in development since 2024 undergoing a full recode in 2025.
I've made sure to catch as much as possible and I have delivered on that promise.

# What we detect
We detect numerous heuristics present for scaffold, killaura, and inventory cheats. We have tested and for the most part patched scaffold and killaura in the following clients:
- Moon
- Rise
- Rise NextGen (Introduced aim flaw which was detected before it came out lol, nice one claude)
- LiquidBounce
- Orchard
- Meteor
- Augustus (Old build)

And probably so much more. Note with certain configurations you may be able to bypass scaffold or killaura, however with our cloud ML aim detection I can say killaura shouldn't be working on these clients, if
you find a working setting or a new one is added and it is now bypassed, be sure to let me know in the issues tab.

Some of our aim checks are running at all times, not just in combat, this means we will also flag badly made; breakers, bow aimbots, and etc basically anything that might move the mouse.

# Why would I get the cloud checks?
The cloud checks are meant for competitive servers with decent player-base which a competent hacker might want to play on, whilst we do not limit you to use it if you are not within this category,
that is what we recommend it for. We have made sure that our cloud checks are as smooth sailing as possible, whilst detections have been a priority so have false positives. Falses can crop up however
using the default recommended settings (threshold at 0.2, streak at 2) maximises detections and minimises false positives and very few problems have resulted with these settings. Typically legit values
are very low at 0.001 or something astronomically small, and cheating values will be higher at 0.2 to 1.

This check is also constantly updated on my backend so to run the latest cloud check you don't even need to restart it will just be running as soon as I push it to production, because of how quick
people receive updates it will make it very hard for cheat developers to compensate and you will end up with massive ban waves with a big enough server.

With all that said, you can get them here https://gamebridgebot.xyz it even comes with a 3-day free trial for a small server to try it out.

# How confident should I be in the bans?
All checks not marked as experimental or mitigation have shown themselves to be stable, and if someone is banned for it, you should expect it to be a correct ban. If any problems do pop up and you can reproduce a false positive,
immediately create an issue on this github! We also have built in punishment waves so your setup punishment command doesn't have to run instantly, you can schedule it to ban every cheater in a wave of 20 minutes or something, this confuses
cheat developers and cheaters alike and has been common practice for anticheats for decades at this point (not just minecraft anticheats).

# Support for geyser
In the coming updates we will make geyser player's exempt for the time being however we do plan to attempt to make a ML aim check for them and perhaps keep open a few aim checks for them too (like J which just checks if you're only rotating on one axis which surely would be a heuristic for both java and bedrock) for scaffold checks on bedrock it's practically pointless anyone who watched a 1 minute video can bridge at the speed of telly bridging so you as a server owner have practically just allowed that and so will we.
