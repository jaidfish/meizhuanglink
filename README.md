# meizhuanglink

little paper plugin i made for a small minecraft server

connects to a discord bot with jda and:
- sends messages on player leave / join
- creates persistent status message showing a list of currently online players

## usage
- add the jar to your paper plugins directory
- start the server to generate config file `config.yml`
- in `config.yml` add your desired discord channel ids for the status message channel and join/leave updates channel
  - leave `status-message-id` blank, this will be automatically filled by the plugin

works on 26.3 paper, untested on anything else!

this is very bad and was made very quickly, for my purposes it works but should not be used for anything serious at all
