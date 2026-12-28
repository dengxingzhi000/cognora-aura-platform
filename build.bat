set JAVA_HOME=C:\Users\Deng\.jdks\graalvm-jdk-21.0.8
set PATH=%JAVA_HOME%\bin;%PATH%
call "C:\Users\Deng\.m2\wrapper\dists\apache-maven-3.10.3-bin\apache-maven-3.10.3\bin\mvn.cmd" clean compile -f com.scm.parent/pom.xml -DskipTests
