# What is required and where to get it


## 'kunden' table entries in DB
1. id-> automatic
1. description: free text, does not matter
1. post_key: 32 character, random. Get it from PW manager, upper case / lower case / numbers
1. email: customer mail
1. pw-hash: generate it with $hash = password_hash($password, PASSWORD_DEFAULT), e.g. on [codeshack.io](https://codeshack.io/php-password-hash-generator/). Store this in the db. 
1. rand-cookie: 64 character, random also get it from PW manager
1. all the other items: use default value

Store the random info in the sm_kunden pw-manager file as well


## prepare my_config_\<idNum>.py
1. make sure it is excluded from git (.gitignore should cover it)
1. set device config with values from above: id, postkey, local ip
1. make sure the debug values are set to production. Maybe leave the use_watchdog to false for the moment (change later on)
1. if available: set the wlan config to correct values. Hexlify can be found in the micropython code: hexlify_wlan(\<wlan_pw>)
1. add this config file to my_config.encrypted.zip


## generate set-up PDF tailored to customer
1. is WLAN configured already?
1. mention the fixed IP -> Fritzbox setup


