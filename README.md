# meizhuanglink

little paper plugin i made for a small minecraft server

connects to a discord bot with jda and:
- sends messages on player leave / join
- creates persistent status message showing a list of currently online players
- edits a voice channel name to show current player count
- displays current player count in its discord activity

## usage
- add the jar to your paper plugins directory
- start the server to generate config file `config.yml`
- in `config.yml` add your desired discord channel ids for the status message channel and join/leave updates channel
  - if you dont want certain features on, just leave their channel id field blank
  - leave `status-message-id` blank, this will be automatically filled by the plugin
- if using a voice channel to show player count, make sure bot has permissions to both view and manage it
  - you need create and lock the channel yourself and then give the id, the bot wont make it or update its permissions
  - also, discord unfortunately rate limits you to 2 channel renames per 10 minutes, so this may be out of date by up to 5 minutes, and edge case exists where the server stopping while this cooldown is active may result in a stale player count

works on 26.3 paper, untested on anything else!

this is very bad and was made very quickly, for my purposes it works but should not be used for anything serious at all