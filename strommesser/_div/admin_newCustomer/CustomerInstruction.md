# Formatting

Use the style as in

# What is required in the customer instruction

## Green box setup
1. picture of RJ45 connector
1. connect the green box (GplugM), setup done already, check whether LED is blinking in about a 1 second rate
1. if no activity is visible, one needs to change polarity of the green box
   1. open it, switch the Jxx switch to the other side
   1. check whether activity is now visible
1. check your router (Fritzbox screenshot). Change the IP to a fixed one and set it to 192.168.178.59
1. open this address on your browser: URL = http://192.168.178.59/cm?cmnd=status%2010
   1. Should get JSON values as follows (screenshot of firefox)


## Display setup
* connect to USB power supply and plug it in. Done


## Web setup
* open https://strommesser.ch/verbrauch/login.php, login with the username \<givenName> and the password \<givenPassword>. You should see the acquired data already (requires 3 measurements, meaning 6 minutes of display run time)
* have a look at Einstellungen: https://strommesser.ch/verbrauch/settings.php to change display settings and Strompreise

