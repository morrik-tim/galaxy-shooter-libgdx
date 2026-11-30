#!/bin/sh

#
# Copyright © 2015 the original authors.
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#      https://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.
#
# SPDX-License-Identifier: Apache-2.0
#

##############################################################################
#
#   Скрипт запуска Gradle для POSIX, сгенерированный Gradle.
#
#   Важно для запуска:
#
#   (1) Для скрипта нужна POSIX-совместимая оболочка. Если /bin/sh ей не
#       соответствует, но у вас есть другая совместимая оболочка, например ksh
#       или bash, запустите скрипт через неё, указав её имя перед командой:
#
#           ksh Gradle
#
#       Упрощённые оболочки вроде BusyBox не подойдут: скрипту нужны все эти
#       возможности POSIX-оболочки:
#         * функции;
#         * подстановки «$var», «${var}», «${var:-default}», «${var+SET}»,
#           «${var#prefix}», «${var%suffix}» и «$( cmd )»;
#         * составные команды с кодом возврата, в частности «case»;
#         * встроенные команды «command», «set» и «ulimit».
#
#   Важно при изменении скрипта:
#
#   (2) Скрипт рассчитан на любую POSIX-оболочку и поэтому не использует
#       расширения Bash, Ksh и других оболочек; в частности, здесь нет массивов.
#
#       Передача параметров одной строкой через пробелы часто приводит к
#       ошибкам и проблемам безопасности. Поэтому параметры по одному
#       накапливаются в "$@", а затем передаются Java.
#
#       Если переменные окружения DEFAULT_JVM_OPTS, JAVA_OPTS и GRADLE_OPTS
#       нужно разделить на отдельные слова, скрипт делает это явно; подробности
#       приведены в комментариях рядом с соответствующим кодом.
#
#       В скрипте учтены особенности AIX, CygWin, Darwin, MinGW и NonStop.
#
#   (3) Скрипт сгенерирован из шаблона Groovy
#       https://github.com/gradle/gradle/blob/HEAD/platforms/jvm/plugins-application/src/main/resources/org/gradle/api/internal/plugins/unixStartScript.txt
#       в проекте Gradle.
#
#       Исходный код Gradle находится по адресу https://github.com/gradle/gradle/.
#
##############################################################################

# Определяет APP_HOME — папку, в которой находится Gradle Wrapper.

# Разыменовывает ссылку: путь $0 может указывать на символическую ссылку.
app_path=$0

# Повторяет поиск, если ссылка указывает на другую ссылку.
while
    APP_HOME=${app_path%"${app_path##*/}"}  # Оставляет завершающий /; при относительном пути результат может быть пустым.
    [ -h "$app_path" ]
do
    ls=$( ls -ld "$app_path" )
    link=${ls#*' -> '}
    case $link in             #(
      /*)   app_path=$link ;; #(
      *)    app_path=$APP_HOME$link ;;
    esac
done

# Обычно это имя скрипта не используется.
# shellcheck disable=SC2034
APP_BASE_NAME=${0##*/}
# Подавляет вывод cd, если задан CDPATH (https://github.com/gradle/gradle/issues/25036).
APP_HOME=$( cd -P "${APP_HOME:-./}" > /dev/null && printf '%s\n' "$PWD" ) || exit

# Использует максимально допустимое число файловых дескрипторов; задайте MAX_FD, чтобы выбрать другое значение.
MAX_FD=maximum

warn () {
    echo "$*"
} >&2

die () {
    echo
    echo "$*"
    echo
    exit 1
} >&2

# Флаги особенностей операционной системы; значения должны быть true или false.
cygwin=false
msys=false
darwin=false
nonstop=false
case "$( uname )" in                #(
  CYGWIN* )         cygwin=true  ;; #(
  Darwin* )         darwin=true  ;; #(
  MSYS* | MINGW* )  msys=true    ;; #(
  NONSTOP* )        nonstop=true ;;
esac

CLASSPATH="\\\"\\\""


# Определяет команду Java, которой будет запущена виртуальная машина.
if [ -n "$JAVA_HOME" ] ; then
    if [ -x "$JAVA_HOME/jre/sh/java" ] ; then
        # В JDK IBM для AIX исполняемые файлы находятся в особой папке.
        JAVACMD=$JAVA_HOME/jre/sh/java
    else
        JAVACMD=$JAVA_HOME/bin/java
    fi
    if [ ! -x "$JAVACMD" ] ; then
        die "ERROR: JAVA_HOME is set to an invalid directory: $JAVA_HOME

Please set the JAVA_HOME variable in your environment to match the
location of your Java installation."
    fi
else
    JAVACMD=java
    if ! command -v java >/dev/null 2>&1
    then
        die "ERROR: JAVA_HOME is not set and no 'java' command could be found in your PATH.

Please set the JAVA_HOME variable in your environment to match the
location of your Java installation."
    fi
fi

# По возможности увеличивает допустимое число открытых файловых дескрипторов.
if ! "$cygwin" && ! "$darwin" && ! "$nonstop" ; then
    case $MAX_FD in #(
      max*)
        # В POSIX-командной оболочке ulimit -H может отсутствовать, поэтому проверяется результат команды.
        # shellcheck disable=SC2039,SC3045
        MAX_FD=$( ulimit -H -n ) ||
            warn "Could not query maximum file descriptor limit"
    esac
    case $MAX_FD in  #(
      '' | soft) :;; #(
      *)
        # В POSIX-командной оболочке ulimit -n может отсутствовать, поэтому проверяется результат команды.
        # shellcheck disable=SC2039,SC3045
        ulimit -n "$MAX_FD" ||
            warn "Could not set maximum file descriptor limit to $MAX_FD"
    esac
fi

# Собирает аргументы для команды Java в обратном порядке:
#   * аргументы командной строки;
#   * имя главного класса;
#   * -classpath;
#   * параметр -D...appname;
#   * --module-path (если он нужен);
#   * переменные окружения DEFAULT_JVM_OPTS, JAVA_OPTS и GRADLE_OPTS.

# В Cygwin и MSYS преобразует пути в формат Windows перед запуском Java.
if "$cygwin" || "$msys" ; then
    APP_HOME=$( cygpath --path --mixed "$APP_HOME" )
    CLASSPATH=$( cygpath --path --mixed "$CLASSPATH" )

    JAVACMD=$( cygpath --unix "$JAVACMD" )

    # Преобразует аргументы, не используя возможности оболочки за пределами /bin/sh.
    for arg do
        if
            case $arg in                                #(
              -*)   false ;;                            # Не преобразует параметры командной строки. #(
              /?*)  t=${arg#/} t=/${t%%/*}              # Проверяет, похож ли аргумент на путь POSIX.
                    [ -e "$t" ] ;;                      #(
              *)    false ;;
            esac
        then
            arg=$( cygpath --path --ignore --mixed "$arg" )
        fi
        # Переставляет аргументы столько раз, сколько их было, чтобы каждый
        # вернулся на исходное место, при необходимости уже в преобразованном виде.
        #
        # Цикл for сохраняет исходный список аргументов до начала обхода.
        # Изменение позиционных параметров не влияет на число итераций и
        # на значение arg в текущем проходе.
        shift                   # Удаляет старый аргумент.
        set -- "$@" "$arg"      # Добавляет преобразованный аргумент в конец.
    done
fi


# Здесь задаются параметры JVM по умолчанию. Дополнительные параметры передаются через JAVA_OPTS и GRADLE_OPTS.
DEFAULT_JVM_OPTS='"-Xmx64m" "-Xms64m"'

# Подготавливает аргументы для команды Java:
#   * DEFAULT_JVM_OPTS, JAVA_OPTS и optsEnvironmentVar не должны содержать команды оболочки;
#     специальные символы в их значениях экранируются.
#   * Например, ${Hostname} не подставляется как переменная окружения, а передаётся Java
#     как буквальный текст '${Hostname}'.

set -- \
        "-Dorg.gradle.appname=$APP_BASE_NAME" \
        -classpath "$CLASSPATH" \
        -jar "$APP_HOME/gradle/wrapper/gradle-wrapper.jar" \
        "$@"

# Завершает работу с понятной ошибкой, если команда xargs отсутствует.
if ! command -v xargs >/dev/null 2>&1
then
    die "xargs is not available"
fi

# Использует xargs для разбора аргументов с кавычками.
#
# Параметр -n1 выводит по одному аргументу на строку и убирает кавычки и обратные косые черты.
#
# В Bash это можно было бы сделать так:
#
#   readarray ARGS < <( xargs -n1 <<<"$var" ) &&
#   set -- "${ARGS[@]}" "$@"
#
# Но в POSIX-оболочке нет ни массивов, ни подстановки команд. Поэтому каждый
# аргумент отдельно передаётся sed, чтобы экранировать символы, значимые для
# оболочки. Затем eval отменяет это экранирование, сохраняя границы аргументов,
# и собирает их в одну команду set.
#
# Это не сработает, если значение одной из переменных содержит перевод строки
# или незакрытую кавычку.
#

eval "set -- $(
        printf '%s\n' "$DEFAULT_JVM_OPTS $JAVA_OPTS $GRADLE_OPTS" |
        xargs -n1 |
        sed ' s~[^-[:alnum:]+,./:=@_]~\\&~g; ' |
        tr '\n' ' '
    )" '"$@"'

exec "$JAVACMD" "$@"
